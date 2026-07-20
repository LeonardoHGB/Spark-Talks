# Análise técnica do STalks (Spark) — segurança, desempenho, UI e código legado

> Documento de referência gerado em **2026-07-19** a partir de uma varredura do repositório
> (`core` ≈ 87.5k linhas Java + plugins) e leitura integral do código customizado do STalks
> (`core/src/main/java/org/jivesoftware/spark/ui/stalks/*`, ~2.700 linhas).
> Serve como mapa de dívidas técnicas e melhorias. Nenhum item aqui foi aplicado ao código ainda —
> é o plano; a implementação deve ser feita em lotes revisáveis (ver "Plano de ação priorizado").

## Sumário executivo

- **As dependências NÃO são o problema.** Ao contrário do esperado num fork do Spark, o `pom.xml` está
  quase todo em versões estáveis recentes e **sem nenhuma CVE aberta**. O "antigo" está no *código*
  legado do Spark (padrões Swing/coleções dos anos 2000), não nas bibliotecas.
- **O código customizado do STalks está limpo e moderno** (trabalho fora da EDT, `SwingWorker`, tratamento
  de erro consistente). Os reparos nele são pontuais: formatadores/fontes em hot paths, vazamento de
  listeners no re-login, privacidade do rich presence e ausência de i18n.
- **Segurança**: os 5 endurecimentos anunciados no README foram confirmados, **exceto** a proteção de SSRF
  do preview de imagem, que é **contornável via redirect HTTP** (achado mais importante). O plugin `meet`
  concentra os outros riscos (Zip Slip + download sem verificação + TLS desabilitado).
- **Desempenho**: o maior ofensor é o *rebuild integral* da lista de contatos a cada evento de presença.

---

## 1. Dependências (`pom.xml`, `core/pom.xml`, `plugins/*/pom.xml`)

**Resultado da auditoria: nenhuma dependência com CVE aberta.** xstream, dom4j e BouncyCastle — as libs
com histórico ruim — estão todas na versão corrigida mais recente.

| Ação | Dependência | De → Para | Motivo |
|---|---|---|---|
| **1** | Smack (`dependency.smack.version` na raiz) | `4.5.0-rc1` → `4.5.0` GA | É um *release candidate* num build de produção; trocar quando a GA sair no Maven Central |
| 2 | httpclient5 (`core/pom.xml`) | `5.6.1` → `5.6.2` | Manutenção (a CVE de auth já está corrigida na 5.6.1; não urgente) |
| 3 | slf4j-api / slf4j-jdk14 (`core/pom.xml`) | `2.0.17` → `2.0.18` | Manutenção trivial |

**Notas de longo prazo (não são versão):**
- Plugin `otr` usa o protocolo **OTR legado** (a lib `otr4j` está atual, mas o protocolo foi superado por
  OMEMO/OX no XMPP moderno). Considerar OMEMO para E2E no futuro.
- Plugin `translator` puxa `libretranslate-java` do **JitPack** (build-from-source), não do Maven Central —
  revisão de supply-chain conforme sua política.
- Plugin `spelling` usa um fork Jitsi congelado de `jmyspell` (aceitável, sem CVE).
- O projeto já tem o profile `owasp-check` (OWASP dependency-check 12.2.1) e regra `dependencyConvergence`
  do enforcer — boa higiene. **Rodar `mvn -Powasp-check verify` no CI** para não regredir.

---

## 2. Segurança

### Verificação das 5 promessas do README

| # | Promessa | Veredito | Onde |
|---|---|---|---|
| 1 | Senhas em AES-256-GCM (chave por instalação), sem 3DES fixo | **CONFIRMADO** (com ressalvas) | `spark/util/Encryptor.java` |
| 2 | Downloads de update/plugin só por HTTPS | **CONFIRMADO** | `CheckUpdates.java:165`, `PluginViewer.java:350` |
| 3 | Correção de SSRF no preview de imagem | **PARCIAL — contornável** | `filetransfer/HttpDownloader.java:112` |
| 4 | Correção de injeção de argumentos | **CONFIRMADO** | `BrowserLauncher.java`, `SparkMeetPlugin.java:271` |
| 5 | Correção de verificação TLS | **CONFIRMADO** (com toggles legados) | `SparkTrustManager.java`, `LoginUIPanel.java:883` |

### Achados priorizados

- **[ALTA] SSRF contornável via redirect HTTP** — `filetransfer/HttpDownloader.java:28-101` (guarda em `:112`).
  O `isDisallowedTarget` só valida a **URL inicial**. O `CloseableHttpClient` segue 301/302/303/307/308
  automaticamente, e os saltos **não são revalidados**. Um contato envia um link para um host público que
  ele controla → o host responde `302 Location: http://169.254.169.254/…` (metadata de nuvem) ou
  `http://localhost:porta/…` → o cliente vira uma sonda SSRF cega contra serviços internos.
  **Correção:** `.disableRedirectHandling()` ou um interceptor que rode `isDisallowedTarget` em cada salto;
  além disso, resolver o IP uma vez e conectar nesse `InetAddress` (fecha também o rebinding abaixo).
- **[MÉDIA] DNS-rebinding (TOCTOU) na mesma guarda** — `HttpDownloader.java:121-128`. O host é resolvido na
  checagem e re-resolvido na conexão. **Correção:** resolver → validar → conectar no mesmo `InetAddress`.
- **[MÉDIA] Plugin `meet`: Zip Slip + download sem verificação de integridade → RCE** —
  `plugins/meet/.../SparkMeetPlugin.java:376-405`. Baixa um runtime Electron (zip do GitHub) e extrai com
  `electronHomePath + File.separator + entry.getName()` **sem normalização de path** (o core em
  `PluginManager.java:857` e `EmoticonManager.java:460` já protege; aqui é a exceção). Os arquivos são
  marcados executáveis e o binário `electron` é executado depois. Sem checksum/assinatura.
  **Correção:** aplicar `toPath().normalize().startsWith(baseDir)` e verificar um SHA-256 fixado antes de extrair.
- **[MÉDIA] Plugin `meet` desabilita validação TLS no navegador embutido** — `SparkMeetPlugin.java:287`
  lança o Electron com `--ignore-certificate-errors` (a URL da conferência pode vir de mensagem de um
  contato). **Correção:** remover a flag; se precisar de servidor OFMeet self-signed, fixar/confiar o cert específico.
- **[BAIXA/MÉDIA] HTML remoto no changelog do updater** — `sparkimpl/updater/CheckUpdates.java:226-229`
  faz `pane.setPage(version.getChangeLogURL())` num `JEditorPane`; a URL não é restrita a HTTPS.
  **Correção:** exigir HTTPS ou renderizar só o texto embutido (`getDisplayMessage()`).
- **[BAIXA] Higiene do `Encryptor`** — AES-256-GCM confirmado (`AES/GCM/NoPadding`, chave de 32 bytes, tag 128
  bits); 3DES legado mantido **só para descriptografar** na migração. Resíduos: a chave-mestra fica em
  **Base64 texto puro** em `security/local.key` (no Windows o `restrictToOwner` cai em
  `File.setReadable/Writable`, que não cria ACL real → proteção depende do diretório de perfil); criptografia
  **determinística** (`syntheticIv`) vaza igualdade de segredos; derivação de subchave é `SHA-256(label||key)`
  em vez de HKDF; o `byte[]` da chave nunca é zerado. Considerar DPAPI/keystore do SO.

### Verificado como OK (sem ação)
- **xstream**: as 4 usos restringem tipos via `allowTypes` (allowlist); nenhum `fromXML` irrestrito em dado remoto.
- **XXE**: `disallow-doctype-decl=true` + entidades externas desabilitadas em `XMLHistoryFile.java` e `EmoticonManager.java`.
- **Injeção de comando**: todos os launches usam `ProcessBuilder` com argv (array) ou `Desktop.browse(URI)`.
  **Não existe `Runtime.exec(String)`** nem concatenação de shell no código.
- **Tokens**: chave-mestra usa `SecureRandom`. `new Random()`/`Math.random()` só em UI cosmética, nunca em segurança.
- **Nenhum** `TrustManager`/`HostnameVerifier` "aceita-tudo" no código; defaults são seguros.

---

## 3. Desempenho

### Custom STalks (maior impacto primeiro)
- **[CRÍTICO] Rebuild integral da lista a cada evento de presença** — `STalksWorkspace.java:186,202,264`.
  Todo pacote de presença/User-Tune/atividade PEP chama `scheduleReload()` (coalescido em 300 ms), que
  **relê o roster inteiro** (`getPresence` + `getUserNicknameFromJID` por entrada) e recria **todas** as
  linhas (`removeAll()` + recriação de avatares/labels/listeners). Em roster movimentado é churn contínuo.
  **Correção:** atualização incremental por JID (só a linha que mudou); cachear nicknames.
- **[ALTO] `SimpleDateFormat`/`Calendar` por mensagem** — `STalksTimes.java:27,34,39,50,53`. Cada
  `relative()/time()/dayLabel()` cria um `SimpleDateFormat`; `sameDay()` cria dois `Calendar`. Renderizar
  uma transcrição aloca 2-3 formatters + vários Calendars por mensagem. **Correção:** migrar para
  `java.time.DateTimeFormatter` (imutável, thread-safe) em `static final`; comparar por `LocalDate`.
- **[ALTO] `revalidate()/repaint()/scrollToBottom()` por mensagem ao carregar histórico** —
  `STalksChatPanel.java:254-256` dentro do loop de `loadHistory`/`renderSessionTranscript`. N passes de
  layout/paint + N `invokeLater`. **Correção:** montar todas as linhas e revalidar/rolar **uma vez** no fim; limitar histórico renderizado.
- **[ALTO] Vazamento de listeners PEP no re-login** — `STalksWorkspace.java:1619,1680`. Os listeners de chat
  usam o padrão `prev*` estático (ok), mas os de PEP/User-Tune **não** — cada reconstrução empilha outro
  listener que dispara `scheduleReload()`. **Correção:** rastrear e remover o listener anterior (espelhar `prevGlobalListener`).
- **[MÉDIO] Fonte alocada por chamada/paint** — `STalksWorkspace.java:1820-1825` (`label()`) e `:1901`
  (`Avatar.paintComponent`). Centenas de `new Font(...)` por refresh; um por repaint de avatar.
  **Correção:** cachear fontes por (estilo,tamanho); calcular a fonte do avatar no construtor.
- **[MÉDIO] Pollers nativos custosos** — `ProcessActivityDetector.java:79` varre **todos** os processos do SO
  a cada 10 s (`p.info()` é syscall por processo) e coleta tudo antes de casar; `SpotifyNowPlaying.java:94`
  faz `EnumWindows`+`OpenProcess` a cada 4 s. **Correção:** intervalos maiores/adaptativos, curto-circuito no
  match durante o stream, cachear PID/HWND do Spotify, pausar quando a app não está em foco.
- **[MÉDIO] Rebuilds integrais em `rebuildActiveNow`/`findContact`/`rebuildConversationRows`/`refreshMembers`** —
  `:1080,1436,1313,1470`. Scans lineares de `allContacts` e `removeAll()`+recriação a cada mensagem/tick.
  **Correção:** `Map<BareJid,ContactVM>`; atualizar só a linha afetada; membros só quando o conjunto muda.
- **[MÉDIO] Mapas sem limite** — `contactTunes`/`contactActivities` (`:121,126`) acumulam entradas de contatos
  que ficam offline sem "clear". **Correção:** podar no `reload()` JIDs que saíram do roster.
- **[MÉDIO] `registerProvider()` a cada login** — `:1617` re-adiciona o provider ao `ProviderManager` global.
  **Correção:** registrar uma vez (guarda estática/init de plugin).

### Core Spark (hot paths herdados)
- **[ALTO] `ContactGroup.getContactItemByJID` copia a lista inteira por lookup** — `ContactGroup.java:438,450`
  (`new ArrayList<>(contactItems)` + scan linear); chamado 30+ vezes por evento de presença via `ContactList`.
  **Correção:** indexar com `Map<BareJid,ContactItem>` (O(1)).
- **[ALTO] `ContactGroup.getContactItems()` copia **e ordena** a cada chamada** — `ContactGroup.java:479-483`.
  **Correção:** manter ordenado no insert ou cachear a view ordenada.
- **[ALTO] `ContactItem` cria `new Font("Dialog",…)` a cada update de presença** — `ContactItem.java:129,457…`.
  **Correção:** cachear o pequeno conjunto de fontes.
- **[MÉDIO] `ReceiveFileTransfer` atualiza a barra a 10 ms (100 Hz)** — `ReceiveFileTransfer.java:391`.
  **Correção:** ~100-200 ms; garantir cancelamento no fim.
- **[MÉDIO] I/O de transcrição/config sem buffer** — `ChatTranscripts.java:135,171` (lê o arquivo inteiro na
  memória; `RandomAccessFile.readLine()` sem buffer, risco de NPE), configs em `FileInputStream`/`FileReader`
  cru (`ContactList.java:179`, `LayoutSettingsManager.java:176`, etc.). **Correção:** buffer + tail limitado + cache.
- **[MÉDIO] `persistChatRoom` na EDT** — chamado em `STalksChatPanel.java:166` antes do SwingWorker.
  **Correção:** mover para o `construct()`.
- **[BAIXO] Verificar `Thread.sleep`/`.get()` fora da EDT** — `ChatRoom.java:207`, `ConferenceUtils.java:77`
  (`worker.get()`), `JoinRoomSwingWorker.java:148` etc. Auditar se algum roda direto em listener.

---

## 4. Código legado e comentários antigos (equipe Spark)

Densidade aproximada (ripgrep): ~41 `TODO/FIXME/HACK/XXX` em 28 arquivos; cabeçalho
`Copyright (C) 2004-2011 Jive Software` em ~200 arquivos (data obsoleta — projeto migrou para Ignite Realtime);
~25 coleções legadas (a maioria `Enumeration`/`Hashtable` **imposta** por JDK/Smack — não vale mexer).

**Limpezas de maior valor:**
- **Componente morto `LoboBrowser`** — `component/browser/EmbeddedBrowserViewer.java:32`
  (`//FIXME SPARK-2388 ... doesn't work anymore`) e `BrowserFactory.java:23` (`JDK 1.4+`). Remover ou substituir.
- **Bloco de teste comentado de ~95 linhas** — `util/StringUtils.java:1280-1374` (`main` com `System.err`). Apagar ou virar teste JUnit.
- **Bug de thread-safety** — `ui/history/AbstractHistoryFile.java:28`: `static final SimpleDateFormat` compartilhado
  entre threads (SDF não é thread-safe). Trocar por `DateTimeFormatter`.
- **Stubs gerados por IDE** — `ui/login/MutualAuthenticationSettingsPanel.java:234,239,244` (`// TODO Auto-generated method stub`).
- **`System.out/err.println` de debug** — `uri/UriManager.java:515,517`, `Spark.java:105,210`. Trocar por `Log`.
- **`printStackTrace()`** — `launcher/Installer.java` (2×), `component/browser/EmbeddedBrowserViewer.java`. Trocar por `Log.error`.
- **Método `@Deprecated` morto** — `preference/Preference.java:94-96` ("Not used anymore"). Candidato a remoção.
- **Refresh de cabeçalho de copyright** (2004-2011 → atual) se for desejado um sweep — commitar **separado** do funcional.

> ⚠️ Conforme o `AGENTS.md`: reformatação/limpeza deve vir em **commits próprios** (`ClassName: reformat`),
> separados de mudanças funcionais. Não misturar as duas coisas.

---

## 5. Melhorias de UI/UX (workspace estilo Discord)

- **[ALTO] Strings hardcoded em pt-BR, fora do i18n.** Toda a UI do STalks tem texto literal
  ("Adicionar contato", "Ativo agora", "Em reunião — ", etc.). O `AGENTS.md` pede novas strings em
  `i18n/spark_i18n.properties` via `SparkRes`. Impacto: impossível traduzir e inconsistente com o resto do Spark.
  **Ação:** externalizar as strings para `SparkRes`.
- **[ALTO] Sem virtualização de mensagens.** `STalksChatPanel` cria uma árvore de `JPanel`+`JTextArea` por
  mensagem; históricos longos incham a memória e travam o layout. **Ação:** limitar a N mensagens + "carregar mais",
  ou reciclar componentes.
- **[MÉDIO] Fonte fixa "Segoe UI".** Fora do Windows (macOS/Linux) cai no fallback e destoa. **Ação:** cadeia de
  fallback (`Segoe UI`, `Inter`, `SF Pro`, `Noto Sans`, sans-serif do sistema).
- **[MÉDIO] Só tema escuro.** As cores são constantes hardcoded; o FlatLaf suporta claro. **Ação:** derivar a
  paleta do `UIManager`/FlatLaf para respeitar tema claro/escuro do usuário.
- **[MÉDIO] Avatares só com iniciais.** O Spark já tem avatares de vCard; a UI nova ignora. **Ação:** carregar a
  foto do vCard quando existir (com cache), cair nas iniciais como fallback.
- **[MÉDIO] Emoji do status limitado a 10 glifos BMP** — `STalksCustomStatusDialog.java:23` (limitação do Swing).
  **Ação:** picker com fonte de emoji colorida ou conjunto de imagens.
- **[BAIXO] Acessibilidade:** status indicado só por cor (daltonismo), sem navegação por teclado na lista de
  contatos, sem `AccessibleName`. **Ação:** ícone/forma além da cor, foco por teclado, rótulos acessíveis.
- **[BAIXO] Sem indicador de digitação / recibo de leitura / editar-apagar mensagem** — recursos que a metáfora
  Discord sugere. Opcional, conforme roadmap.
- **[BAIXO] Consentimento/Privacidade do rich presence** (ver seção 6) tem impacto direto de UX (toggle nas Configurações).

---

## 6. Notas específicas do código customizado (leitura integral)

- **Privacidade/consentimento do rich presence.** `SpotifyNowPlaying` e `ProcessActivityDetector` iniciam
  automaticamente e **publicam para todos os contatos** o que você joga / em qual reunião está / que música
  ouve — **sem opção de desligar**. `ProcessActivityDetector` lê a linha de comando de **todos** os processos.
  **Ação:** preferências opt-in/opt-out (ex.: "Compartilhar jogo/reunião", "Compartilhar Spotify") e persistir em `LocalPreferences`.
- **`new Locale("pt","BR")` deprecado no Java 19+** — `STalksTimes.java:20`. Trocar por `Locale.of("pt","BR")`
  (ou `Locale.forLanguageTag("pt-BR")`).
- **Ciclo de vida / `dispose()` ausente** — `STalksWorkspace` adiciona `RosterListener`, `Timer` (`reloadTimer`,
  `membersTimer`) e listeners PEP sem removê-los ao trocar de conta. Ver vazamento na seção 3.
- **Bom e digno de manter:** trabalho de rede/IO em `SwingWorker`; coalescência de eventos de roster (300 ms);
  `checkToken` no `STalksAddContactDialog` contra respostas fora de ordem; sondagem de existência via XEP-0012
  (LastActivity) bem documentada; ícones vetoriais próprios (evitam glifos de emoji faltando); tratamento de erro
  uniforme via `Log`.

---

## 7. Documentação desatualizada

- **`AGENTS.md`** diz "written for Java 11 as a baseline" e "JDK: Java 11 or newer", mas o `pom.xml` fixa
  `maven.compiler.release=21` e o `README` diz Java 21. **Alinhar o `AGENTS.md` para Java 21.**

---

## 8. Stack legada (a fundação tecnológica)

Diferente das seções acima (sintomas pontuais), aqui está a *arquitetura de base* herdada do Spark
(2004–2011, Jive Software). O ponto central: **a stack é sólida e estável, mas idiomaticamente presa
ao Java 5–8**, mesmo compilando para Java 21. Nada aqui é uma CVE ou bug agudo — é dívida estrutural
que encarece manutenção e onboarding.

> **Restrições que NÃO devem ser tocadas** (por decisão de produto no `AGENTS.md`): não reescrever a UI
> para outro framework (Swing é a base); preservar `org.jivesoftware.spark.*` como API pública de plugins.
> Portanto o caminho é **modernização incremental dentro do Swing**, não rewrite.

### 8.1 Concorrência / threading (a maior dívida da fundação)
- **`SwingWorker` customizado** — `spark/util/SwingWorker.java` (Derek DeMoro, 2004). É a cópia do exemplo
  pré-Java-6 da Sun, anterior ao `javax.swing.SwingWorker` (que chegou no Java 6, 2006). Usado em **46
  arquivos** — e o próprio código novo do STalks adotou ele (9 usos em `STalksWorkspace`/`ChatPanel`/`AddContactDialog`).
  Problemas: (1) **sem tipos** — `construct()`/`getValue()` retornam `Object`, forçando casts com
  `@SuppressWarnings("unchecked")` (visível em `STalksWorkspace.reload()`); (2) **cria uma `Thread` crua por
  instância** (`new Thread(doConstruct)`), sem pool — cada `.start()` gera uma thread do SO; (3) sem API de
  progresso, cancelamento propagado ou encadeamento. **Modernização:** `javax.swing.SwingWorker<T,V>` (tipado,
  pool compartilhado, `done()` na EDT) ou `CompletableFuture.supplyAsync(..., TaskEngine pool)` + `thenAccept`
  via `SwingUtilities.invokeLater`. Baixo risco por arquivo; alto volume.
- **`TaskEngine`** — `spark/util/TaskEngine.java` (Matt Tucker, 2004), usado em 26 arquivos. Singleton que
  combina um `java.util.Timer` **legado** (thread única; uma task que estoura pode derrubar o agendador) com
  um `Executors.newCachedThreadPool()` **ilimitado** (sob carga pode abrir threads sem teto). **Modernização:**
  um único `ScheduledThreadPoolExecutor` (agenda + executa, com tamanho limitado) substitui Timer+pool.
- **Threading disperso:** 7 `new Thread(` cruas (incluindo os pollers do STalks — `ProcessActivityDetector`,
  `SpotifyNowPlaying` — que fazem seu próprio `new Thread`), 75 `invokeLater` e **12 `invokeAndWait`** (em 7
  arquivos; `invokeAndWait` é propenso a deadlock e deve ser auditado). Não há um executor único e coeso: convivem
  o `SwingWorker` legado, o `TaskEngine`, threads cruas e `javax.swing.Timer`. **Modernização:** padronizar em
  `TaskEngine` (modernizado) + `SwingWorker` de `javax`; eliminar threads cruas e `invokeAndWait`.

### 8.2 Persistência e configuração
- **XStream (XML)** para preferências — `CustomMessages.java`, `SoundPreference.java`, `CheckUpdates.java`.
  Serialização XML verbosa e pesada (e historicamente sensível — já com allowlist, ver seção 2).
  **Modernização (opcional):** JSON (Jackson) ou `java.util.prefs`/`Properties` para configs simples.
- **`java.util.Properties`** em ~14 arquivos como store de settings — funcional, mas sem tipagem/esquema e às
  vezes relido do disco (ver I/O na seção 3). Legado aceitável; melhorar só onde há releitura repetida.

### 8.3 XML e parsing
- **dom4j + jaxen** (DOM + XPath, estilo anos 2000) em 4 arquivos. O Smack moderno já usa seu próprio parser;
  o dom4j sobrevive em código de config/histórico. Estável, sem CVE — **baixa prioridade**, migrar só se o arquivo for mexido.

### 8.4 Logging
- Cadeia **`Log` (wrapper próprio) → SLF4J 2.0 → `slf4j-jdk14` (java.util.logging)**. O `java.util.logging` é o
  backend mais lento e menos flexível. O wrapper `Log` em si é bom (fachada estável). **Modernização (opcional):**
  trocar o binding por Logback ou Log4j2 (só mudança de dependência + config; a API `Log` não muda). Baixa prioridade.

### 8.5 Look and Feel / theming
- **FlatLaf 3.7.2 (moderno) é a base** — bom. Porém há ~8 arquivos com `UIManager.put`/LAF manual e, no STalks,
  a paleta é **hardcoded** (não derivada do FlatLaf/`UIManager`), o que impede temas claro/escuro (ver seção 5).
  **Modernização:** centralizar tokens de cor derivados do FlatLaf; remover overrides manuais espalhados.

### 8.6 Sistema de plugins
- Framework **próprio** baseado em `plugin.xml` + classloader + instanciação por reflexão (10 plugins). Não é OSGi;
  é o modelo de extensão do produto e uma **API pública** (não mexer na assinatura). Legado por design — **manter**,
  apenas documentar. Risco: carrega/executa código de plugin com poucas fronteiras de sandbox (relevante para o
  achado do plugin `meet` na seção 2).

### 8.7 Build, empacotamento e runtime
- **Maven multi-módulo** (moderno, plugins atualizados) + **maven-assembly** + **install4j 12** (instalador
  comercial; `install4j-runtime` no classpath). Alvo **Java 21** (bom). Ponto de atenção: shippar dependência de
  runtime de um instalador comercial e manter o `install4j-runtime` alinhado à versão da ferramenta de build.

### 8.8 Idiomas de linguagem (Java 21 alvo, código Java 5–8)
- Apesar do alvo Java 21, o código legado usa idiomas antigos: `record`/`sealed` aparecem em **1 arquivo** só;
  predominam classes-modelo verbosas, `switch` statement clássico, coleções destipadas via `SwingWorker`.
  **Modernização gradual:** ao editar um arquivo, adotar `record` para VMs/DTOs imutáveis, `switch` expression,
  e o `SwingWorker` tipado — sempre conforme o `AGENTS.md` (sem `var`/`Optional` gratuitos; reformatação em commit separado).

**Resumo da stack legada:** Swing (constraint) + `SwingWorker`/`TaskEngine` caseiros de 2004 + XStream/Properties +
dom4j + j.u.l, tudo rodando sobre Java 21. Nada quebrado; muita dívida idiomática. O maior retorno de modernização
está em **8.1 (concorrência)**: unificar o modelo de threading reduz threads cruas, casts destipados e risco de deadlock
em todo o app — inclusive no código novo do STalks, que herdou o `SwingWorker` legado.

---

## Plano de ação priorizado

**Segurança primeiro (baixo risco, alto valor):**
1. `HttpDownloader`: desabilitar/validar redirects + conectar no IP resolvido (SSRF + rebinding).
2. Plugin `meet`: guarda de Zip Slip + verificação SHA-256; remover `--ignore-certificate-errors`.
3. `CheckUpdates`: restringir o changelog a HTTPS (ou só texto).

**Desempenho (impacto perceptível):**
4. `STalksWorkspace`: atualização incremental por JID em vez de rebuild total; remover listeners PEP no re-login.
5. `STalksTimes`: migrar para `java.time`; `STalksChatPanel`: batch de layout ao carregar histórico.
6. `ContactGroup`: indexar por `Map<BareJid,…>`; `ContactItem`/`label()`/`Avatar`: cachear fontes.

**Manutenção / modernização (commits separados de reformatação):**
7. `AbstractHistoryFile`: `static SimpleDateFormat` → `DateTimeFormatter` (bug de thread-safety).
8. Remover `LoboBrowser` morto, bloco comentado em `StringUtils`, stubs e `System.out/err` de debug.
9. Bumps de dependência: Smack GA, httpclient5 5.6.2, slf4j 2.0.18. Rodar `owasp-check` no CI.
10. Alinhar `AGENTS.md` para Java 21.

**UI/UX (conforme roadmap):**
11. Externalizar strings pt-BR para `SparkRes` (i18n).
12. Preferências de privacidade do rich presence; virtualização de mensagens; fallback de fonte; avatares de vCard.

**Stack legada (estrutural — gradual, sem rewrite; ver seção 8):**
13. Unificar o modelo de threading: migrar do `SwingWorker` caseiro para `javax.swing.SwingWorker` tipado
    (começando pelo código novo do STalks) e do `Timer`+`newCachedThreadPool` do `TaskEngine` para um
    `ScheduledThreadPoolExecutor`; eliminar `new Thread` cruas e auditar os 12 `invokeAndWait`.
14. Modernização idiomática ao tocar cada arquivo (`record` para VMs/DTOs, `switch` expression); centralizar
    tokens de cor no FlatLaf; (opcional) trocar o binding de log `slf4j-jdk14` por Logback. Sempre em commits
    separados de mudança funcional, conforme o `AGENTS.md`.

---
*Fim do documento. Atualize-o conforme os itens forem implementados.*
