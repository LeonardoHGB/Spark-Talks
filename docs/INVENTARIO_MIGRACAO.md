# Inventário de migração — STalks (base Spark) → stack nova

> Documento de trabalho gerado em **2026-07-19**. Objetivo: mapear **tudo** o que o sistema atual é e faz,
> para planejar a reconstrução numa **stack diferente**. Este é o inventário/contrato; a escolha da stack-alvo
> e o plano de execução vêm depois (ver "Decisões em aberto" no fim).
>
> Complementa o `docs/ANALISE_STALKS.md` (que trata de *consertar* a stack atual). Aqui o foco é *reconstruir*.

## ⚠️ Status do `AGENTS.md`

As **restrições de stack** do `AGENTS.md` estão **revogadas** por decisão do dono do projeto (2026-07-19):
não valem mais "não reescrever a UI para outro framework", "Swing é a base", "Java 11 baseline", "JUnit 4",
"preservar `org.jivesoftware.spark.*` como API". Vamos montar uma stack nova. As partes ainda úteis do
`AGENTS.md` são apenas os comandos de build/test (que dependem da stack escolhida). *O arquivo pode ser
apagado/reescrito quando a stack-alvo estiver definida — não o removi ainda por ser destrutivo; é só pedir.*

---

## 0. Decisões de stack tomadas (2026-07-19)

| Eixo | Decisão | Notas |
|---|---|---|
| Runtime | **Fica na JVM** | Reusa Smack e toda a lógica de integração; interop total com o código atual durante a transição |
| Linguagem | **Kotlin** (recomendado) | Interop 100% com o Java/Smack existente; coroutines |
| UI framework | **Compose Multiplatform (Desktop)** — *recomendação* | Declarativo/reativo: resolve a dor do rebuild-por-evento (estado→recomposição); tema claro/escuro nativo. Plano B: JavaFX |
| Engine XMPP | **Manter Smack 4.5** | Mantém os ~15 managers e providers custom; migração vira "troca de UI sobre back-end JVM" |
| Concorrência | **Kotlin Coroutines + Flow** | Substitui o `SwingWorker`/`TaskEngine` caseiros e as threads cruas; `StateFlow` alimenta a UI reativa |
| E2E | **OMEMO** (`smack-omemo` + `smack-omemo-signal`), **dropar OTR** | E2E moderno padrão no XMPP |
| Escopo v1 | **MVP enxuto** | login + roster + chat 1:1 + MUC + presença + transferência + histórico + rich-presence STalks |
| DI | Substituir `SparkManager` por container leve (ex.: **Koin**) | Ver seção 4 |
| Build | **Gradle (Kotlin DSL)** no lugar do Maven | Alinhado a Kotlin/Compose |
| Empacotamento | Compose packaging / **jpackage** / Conveyor (a definir) | Substitui install4j |
| Persistência | Manter `.properties`/XML no MVP **com importadores**; avaliar SQLite (**SQLDelight**) depois | Ver seção 8 |

**Ainda em aberto:** modelo de plugins (barramento SPI vs módulos de core); se gateways entram no MVP (dependem de
Openfire) — atualmente **fora** do MVP enxuto. As seções abaixo continuam sendo o inventário de referência.

---

## 1. Escala e forma do sistema (o que estamos migrando)

| Métrica | Valor |
|---|---|
| Código Java total | **~107k LOC / 553 classes** |
| — `core` | 87.5k LOC / 422 classes |
| — plugins (11) | 19.4k LOC / 131 classes |
| Idiomas (i18n) | **21 locales**, ~1.110 chaves (`spark_i18n*.properties`) |
| Recursos de imagem | ~1.038 ícones/imagens (PNG/GIF) |
| Áreas funcionais | ~20 (ver seção 4) |
| XEPs em uso | 0045, 0048, 0016, 0055, 0147, 0153, 0163/PEP, 0118, 0363, 0012, 0085, 0280, 0368, 0380, 0483 + `urn:stalks:activity` |
| Build/empacotamento | Maven multi-módulo + maven-assembly + **install4j** (instalador nativo) |
| CI | GitHub Actions, Java **21 e 25** (Zulu), `mvn verify` |
| Runtime alvo atual | Java 21 (Swing + FlatLaf 3.7.2 + Smack 4.5) |

**Leitura:** o "app" é grande em *superfície funcional* (features + 21 idiomas + 1000 ícones), não em complexidade
algorítmica. O custo da migração está em **reproduzir o contrato de features e a integração XMPP**, não em lógica difícil.

---

## 2. Mapa de módulos Maven

| Módulo | Produz | Relevância p/ rebuild |
|---|---|---|
| `core` (`spark-core`, jar `spark`) | O cliente inteiro: UI, bootstrap, glue XMPP. Main-class `org.jivesoftware.Spark` | **É o que importa.** |
| `emoticons` | 4 zips de emoticons consumidos em runtime | Reaproveitar assets ou descartar |
| `plugins/*` (11 funcionais) | Bundles de plugin opcionais | Decidir keep/rewrite/drop (seção 6) |
| `plugins/assembly-descriptor`, `plugins/plugin` | Tooling de build (descriptor + parent POM) | Descartável na stack nova |
| `distribution` | Distribuição final + `install4j` (instaladores nativos) | Substituir pelo empacotador da stack nova |

---

## 3. Arquitetura & bootstrap (o esqueleto)

Sequência de startup (não é framework — é um script linear dentro do login):

1. **`org.jivesoftware.Spark.main`** (`Spark.java:125`) — exception handler; parse de args e URIs `xmpp:`;
   `initializeFolders()` cria `%APPDATA%\<userconf>\{bin,logs,plugins,resources,security,user,xtra}`;
   `SparkCompatibility.migrateSettings()`; `loadLanguage()`; carrega Look&Feel (FlatLaf).
2. **`LoginUIPanel.invoke()`** (`gui/LoginUIPanel.java:742`) — monta e mostra o `JFrame` de login (foi reescrito no
   STalks: "Spark Login v2", labels em pt-BR, painel de QR decorativo).
3. **`LoginUIPanel.login()`** (`:1219`, fora da EDT via `TaskEngine`) — monta `XMPPTCPConnectionConfiguration`,
   `new XMPPTCPConnection`, `connect()`, `login()`. Habilita `ReconnectionManager` (FIXED_DELAY), `CarbonManager`
   (XEP-0280), `ChatStateManager`. **Stream Management está desligado** (`setUseStreamManagementDefault(false)`, TODO SPARK-2140).
4. **`afterLogin()`** (`:775`) — `PluginManager.loadPlugins()` (carrega jars de plugin do disco).
5. **`startSpark()`** (`:1425`, EDT) — cria `MainWindow` + `Workspace`; monta split-pane (esquerda = contact list,
   direita = `ChatContainer`); `workspace.buildLayout()`.
   **Injeção STalks** (`:1476-1482`): instancia `STalksWorkspace`, adiciona como card `"STALKS_WORKSPACE"` e troca
   para ele — a UI Discord roda **por cima do workspace clássico, que continua vivo embaixo**.
6. **Init tardia de plugins** — `ContactList.initialize()` → `Workspace.loadPlugins()` → `PluginManager.initializePlugins()`.

**Contêineres de UI centrais:** `MainWindow` (JFrame raiz) · `Workspace` (CardLayout + `SparkTabbedPane`) ·
`ContactList`/`ContactGroup`/`ContactItem` (roster) · `ChatContainer`/`ChatFrame`/`ChatRoom` (chat em abas) ·
`STalksWorkspace` (a UI nova).

**Ciclo de vida:** conexão criada só em `LoginUIPanel.login()`, guardada em `SessionManager` (implementa
`ConnectionListener`, restaura presença no reconnect). Logout/shutdown/restart em `MainWindow`
(`shutdown()`/`logout()`/`closeConnectionAndInvoke()` + `Restarter`). `MainWindowListener` é o hook de shutdown.

---

## 4. `SparkManager` — o service-locator a substituir

Classe estática (`spark/SparkManager.java`) com singletons lazy. **É o "container DI" de fato** — a stack nova
precisa de um substituto (DI real). Getters expostos:

`getMainWindow` · `getSessionManager` · `getConnection` (a conexão global) · `getSoundManager` ·
`getPreferenceManager` · `getMucManager` · `getDiscoManager` · `getRoster` · `getUserManager` · `getChatManager` ·
`getUriManager` · `getWorkspace` · `getMessageEventManager` · `getVCardManager` · `getNativeManager` ·
`getTransferManager` · `getSearchManager` · `getContactList` — mais helpers de diretório por usuário
(`getUserDirectory/getContactsDir/getTranscriptDir/getVCardsDir`), clipboard e features.
Companheiros fora do `SparkManager`: `PresenceManager` e `PluginManager.getInstance()`.

---

## 5. Inventário de features (o contrato funcional a reproduzir)

Cada área = um bloco de funcionalidade que a stack nova precisa reentregar (ou decidir descartar). Classes-âncora entre parênteses.

1. **Autenticação/Login** — form de login (`LoginUIPanel`); SASL PLAIN/EXTERNAL/**GSSAPI/Kerberos SSO** (`SASLGSSAPIv3CompatMechanism`, `GSSAPIConfiguration`); **auth mútua por certificado** (`MutualAuthenticationSettingsPanel`); criação de conta (`AccountCreationWizard`); troca de senha.
2. **TLS/Certificados** — trust manager custom + store de exceções (`SparkTrustManager`, `SparkExceptionsTrustManager`); UI de gestão de certs (`CertificateController`, `CertManager`); STARTTLS e **Direct TLS XEP-0368**.
3. **Roster/Contatos** — árvore de grupos/contatos (`ContactList`/`ContactGroup`/`ContactItem`); adicionar/remover/assinar (`RosterDialog`, `SubscriptionDialog`); popup de info (`ContactInfoWindow`); contatos frequentes.
4. **Chat 1:1** — `ChatManager`/`ChatRoomImpl`; campo de envio com autocomplete (`ChatAreaSendField`); render de mensagens/links/emoticons (`ChatArea`, `LinkInterceptor`); estados de digitação XEP-0085 (`ChatStatePanel`); buzz/nudge (`BuzzPlugin`, `ShakeWindow`); broadcast.
5. **Grupo/MUC (XEP-0045)** — `GroupChatRoom`; join/create (`JoinConferenceRoomDialog`, `RoomCreationDialog`); browse de serviços/salas (`ConferenceServiceBrowser`, `ConferenceRoomBrowser`, `ConferenceUtils`); participantes/roles/bans; convites; forms de config (`DataFormUI`); **bookmarks XEP-0048** (`BookmarkPlugin`).
6. **Presença/Status** — barra de status (`StatusBar`); status custom (`CustomMessages`); alerta de mudança de presença; **detecção de idle por SO** (`WindowsIdleTimeDetector`/`MacIdleTimeDetector`/`X11IdleTimeDetector`).
7. **Transferência de arquivo** — P2P SI/SOCKS5 (`SparkTransferManager`); UI de progresso (`SendFileTransfer`/`ReceiveFileTransfer`); **HTTP File Upload XEP-0363** (`SparkFileUploadPlugin`, `HttpDownloader`); preview de imagem/link (`ImagePreview`, `LinkPreview`); drag&drop.
8. **vCard/Perfil/Avatar** — cache e manager (`VCardManager`); editor (`VCardEditor`); avatar crop/upload; **avatar XEP-0153** (`VCardUpdateExtension`).
9. **Histórico/Transcrições** — render (`TranscriptWindow`); persistência XML por-JID (`ChatTranscripts`, `ChatTranscript`); browser de histórico (`HistoryWindow`, `XMLHistoryFile`); imprimir.
10. **Preferências** — framework de páginas (`Preference`/`PreferenceManager`); diálogo (`PreferenceDialog`); storage (`LocalPreferences`/`SettingsManager`); temas/L&F (`ThemePanel`, `LookAndFeelManager`, `lafs/*`); layout de janela.
11. **Notificações/Som/Tray** — toaster (`SparkToaster`); prefs de notificação; som (`SoundManager`); **system tray** (`SysTrayPlugin`); flashing.
12. **Auto-update & Plugins** — checar/baixar versão (`CheckUpdates`, `SparkVersion`); runtime de plugins (`PluginManager`, `Plugin`, `PluginClassLoader`); viewer (`PluginViewer`); gating por feature/enterprise (`Features`, `Enterprise`).
13. **Emoticons/Spell/URI/Busca** — emoticons (`EmoticonManager`); URLs/browser (`BrowserLauncher`, `component/browser/*`); **URIs `xmpp:` XEP-0147** (`UriManager`); **busca de usuários XEP-0055** (`SearchManager`, `UserSearchForm`); atalhos/args de chat.
14. **Gateways/Transports** — bridging para redes externas via transports do servidor (`GatewayPlugin`); metadados por rede: Discord, Facebook, Telegram, WhatsApp, Signal, Matrix, IRC, QQ, RSS, Sametime, GaduGadu, MySpace, Simple.
15. **Listas de privacidade (XEP-0016)** — block/allow (`PrivacyManager`, `SparkPrivacyList`, `PrivacyPreferences`).
16. **Misc** — scratchpad/notas/tarefas (`ScratchPadPlugin`); auto-start no login do SO; ferramentas Jabber (browse/version/disco); troca de idioma; envio de pacote raw/comandos ad-hoc.
17. **STalks (custom, ~3.7k LOC)** — `STalksWorkspace` (workspace Discord), `STalksChatPanel`, `STalksActivity` (rich presence `urn:stalks:activity` via PEP), `ProcessActivityDetector` + `SpotifyNowPlaying`, `STalksAddContactDialog`, `STalksCustomStatusDialog`, `STalksTimes`. **Estas são as features que motivam o produto** — prioridade máxima na stack nova.

> **Não existe** áudio/vídeo (Jingle) nem telefonia no core — só o plugin `meet` (Electron externo). Spell-check é plugin.

---

## 6. Sistema de plugins & inventário (keep / rewrite / drop)

**Modelo de extensão:** interface `Plugin` de 4 métodos (`initialize`/`shutdown`/`canShutDown`/`uninstall`) +
manifesto `plugin.xml` (parseado com dom4j) + `PluginClassLoader` (URLClassLoader que injeta `lib/*.jar`) +
instanciação por reflexão (construtor sem args). Ordenação topológica manual por `<depends>`. **A superfície real
não é a interface `Plugin`** — é o conjunto de managers do `SparkManager` (chat, preferences, transfer, native,
connection) + hooks de UI do `ChatRoom`/`Workspace`. Os ~22 "plugins internos" (`InternalPlugins`) usam a mesma
interface para features de core (systray, sons, emoticons, histórico, HTTP upload…).

| Plugin | LOC | Dep externa / nativo | Sugestão |
|---|---|---|---|
| **fastpath** | ~8.700 | smackx-workgroup | **Drop** salvo se helpdesk/filas for escopo (é metade dos plugins) |
| **flashing** | ~540 | DLL JNI (Windows) | **Rewrite** → API de atenção do SO (trivial na stack nova) |
| **meet** | ~1.430 | **baixa Electron em runtime** | **Rewrite/drop** → webview embutido ou link p/ browser |
| **otr** | ~1.310 | otr4j | **Drop/substituir por OMEMO** (E2E moderno) |
| **reversi** | ~1.580 | — | **Drop** (jogo) |
| **roar** | ~2.250 | .dylib (macOS) | **Rewrite** → notificações nativas do SO |
| **spelling** | ~725 | jmyspell + dicionários | **Rewrite** → spellcheck nativo do editor/webview |
| **tictactoe** | ~1.500 | — | **Drop** (jogo) |
| **transferguard** | ~620 | — | **Keep/rewrite** (política de bloqueio de transferência — segurança) |
| **translator** | ~710 | libretranslate-java | **Keep/rewrite** (design limpo; re-apontar API) |

**Decisão de fundo:** manter um barramento de plugins extensível, ou dobrar essas features como módulos de core na stack nova?

---

## 7. Camada XMPP/Smack (o que reusar ou reimplementar)

- **Conexão** criada e configurada **dentro do `LoginUIPanel`** (não há factory reutilizável) — `retrieveConnectionConfiguration()` + `configureConnectionTls()`. **Extrair uma connection factory limpa é uma das primeiras tarefas da stack nova.**
- **Dono do ciclo de vida:** `SessionManager` (conexão + disco inicial + `PrivateDataManager` + restauro de presença no reconnect).
- **Managers Smack usados:** Roster, MultiUserChatManager, ServiceDiscoveryManager, MessageEventManager, ChatStateManager, CarbonManager (0280), PepManager/PubSub (0163), vCard, FileTransfer, PrivacyListManager, PrivateDataManager, ReconnectionManager. **Stream Management (0198) desligado** — candidato a religar na stack nova.
- **Providers/extensões custom registrados via código** (não há `smack.providers` XML): `Features`, `SparkVersion` (IQ de update), `VCardUpdateExtension` (0153), `Gateway` (IQ), e **`STalksActivity`** (`urn:stalks:activity`, via PEP).
- **Decisão de stack:** manter **Smack** (Java) como engine XMPP mesmo mudando a UI? Ou trocar por lib XMPP de outro ecossistema (ex.: `xmpp.js`/`stanza.io` em JS/TS, `slixmpp` em Python, `go-xmpp`, `Prosody`-side)? Isto define se a migração é "só UI" ou "full rewrite". **Maior eixo de decisão** (ver seção 10).

---

## 8. Persistência & armazenamento (formatos a migrar/importar)

- **Paths por SO:** base `%APPDATA%\<userconf>` (Win) / `user.home`; cache em `%LOCALAPPDATA%`/`~/Library/Caches`/`$XDG_CACHE_HOME`. Diretório por usuário = `.../user/<bareJID>/` com `contacts/`, `transcripts/`, `vcards/`.
- **Settings:** `spark.properties` via `java.util.Properties` (`SettingsManager`/`LocalPreferences`), com migração versionada (`CURRENT_SETTINGS_VERSION=2`, ~120 chaves default). *(Nota: a análise anterior citou XStream para settings; a verdade é `.properties`; XStream só em `CustomMessages`/`SoundPreference`/`CheckUpdates`.)*
- **Transcrições:** XML por-JID em `transcripts/` (`<jid>.xml` + `<jid>_current.xml` capado). Parse via `SmackXmlParser`.
- **Credenciais:** `Encryptor` — **AES-256-GCM**, chave-mestra aleatória por instalação em `security/local.key` (permissões owner-only), nonce SIV determinístico; path 3DES legado só p/ descriptografar (migração).
- **vCard/avatar:** XML em `vcards/`, avatares PNG em `contacts/` por hash; `VCardUpdateExtension` (0153).
- **Migração de dados:** se a stack nova mudar de formato, precisa de **importadores** para settings `.properties`, transcrições XML e o `local.key`/senhas (senão o usuário perde histórico e logins salvos).

---

## 9. Recursos & i18n (3 camadas, 21 idiomas)

- **`Res`** (strings, `ResourceBundle` sobre `spark_i18n*.properties`) · **`SparkRes`** (ícones/imagens via enum `Icon`) · **`Default`** (branding + feature-flags via `default.properties`: `MAIN_IMAGE`, `HOST_NAME`, cores, toggles como `HISTORY_DISABLED`, `DISABLE_UPDATES`…). Plugins injetam recursos via `PluginRes`.
- **21 locales**, ~1.110 chaves, geridos via **Transifex** (`.transifex.yml`). **Ativo enorme a preservar** — a stack nova deve importar esses bundles (converter `.properties` → formato i18n do novo framework) para não perder 21 traduções.
- **Branding/tema:** `default.properties` + `ColorSettings`/`LookAndFeelManager` + LaFs FlatLaf. No STalks a paleta Discord é hardcoded (não deriva do FlatLaf).

---

## 10. Decisões em aberto para a stack nova (eixos de decisão)

Estes eixos determinam todo o resto. **Preciso da sua direção nestes pontos antes de mapear old→new em detalhe:**

1. **Ecossistema/UI framework** — para onde vamos? Ex.: **Electron/Tauri + React/TS** (web-tech, reaproveita conhecimento Discord-like), **Kotlin + Compose Multiplatform** (JVM, reusa Smack direto), **Flutter/Dart**, **.NET/Avalonia**, **JavaFX** (menos salto). Muda 100% da camada de UI (as ~180 classes Swing).
2. **Engine XMPP** — **manter Smack** (só troca UI, back-end JVM) vs **trocar por lib XMPP do novo ecossistema** (xmpp.js/stanza, slixmpp, go-xmpp…). Define se é "reskin sobre JVM" ou "rewrite total". Impacta os ~15 managers Smack e todos os providers custom.
3. **Modelo de plugins** — manter barramento extensível (SPI) ou virar módulos de core? Quais dos 11 plugins entram no MVP?
4. **E2E encryption** — adotar **OMEMO** (recomendado) no lugar de OTR?
5. **Persistência** — manter `.properties`/XML (com importadores) ou migrar para SQLite/JSON? Precisamos de importadores dos dados atuais?
6. **Empacotamento/distribuição** — substituto do install4j (ex.: Tauri bundler, electron-builder, jpackage, MSIX…).
7. **Escopo de features do MVP** — quais das 20 áreas da seção 5 entram na v1? (Sugestão de núcleo: login/roster/1:1/MUC/presença/transferência/histórico/STalks rich-presence.)

---

## 11. O que aproveitar × reconstruir × descartar (visão rápida)

- **Aproveitar (conhecimento/ativos):** protocolo/XEPs em uso (contrato XMPP), as **21 traduções**, os ícones, a lógica das features STalks (rich presence, add-contact via XEP-0012, agrupamento de mensagens), o modelo de dados de settings/transcrições (para importadores), o endurecimento de segurança (AES-256-GCM, HTTPS-only, sanitização).
- **Reconstruir:** toda a camada Swing (~180 classes UI), a connection factory (extrair do login), o service-locator (`SparkManager` → DI), plugins flashing/roar/spelling/meet (nativo/Electron), empacotamento.
- **Descartar:** games (reversi/tictactoe), provavelmente fastpath (helpdesk), OTR (→OMEMO), tooling de build Maven/assembly/install4j, `AGENTS.md` (constraints), código morto já mapeado (LoboBrowser, bloco comentado em `StringUtils`, etc. — ver `ANALISE_STALKS.md` seção 4).

---

## 12. Riscos & pegadinhas de migração

- **Login acoplado à UI:** conexão/SASL/TLS estão dentro do `LoginUIPanel` — extrair antes de tudo.
- **Stream Management desligado** (0198) — religar melhora resiliência móvel/rede instável.
- **Superfície de segurança a preservar** (ver `ANALISE_STALKS.md` seção 2): SSRF do preview, sanitização de argumentos, HTTPS-only, validação TLS. Não regredir na stack nova.
- **Dados do usuário:** sem importadores, migrar perde histórico, senhas e certificados confiados.
- **Dependência de servidor:** várias features assumem **Openfire** (fastpath/workgroup, gateways/transports, busca, last-activity probe do add-contact). O escopo do servidor limita o que faz sentido portar.
- **21 idiomas:** re-traduzir do zero é caro; planejar conversão dos bundles.

---

## 13. Próximos passos sugeridos

1. **Definir os 7 eixos da seção 10** (te pergunto a seguir os principais).
2. Com a stack-alvo escolhida, produzir o **mapa old→new** por área de feature (seção 5) e um **plano de MVP**.
3. Extrair primeiro uma **connection factory XMPP** limpa (desacoplar do login) — é o alicerce.
4. Definir **importadores** de dados (settings/transcrições/chaves) se o formato mudar.

---
*Documento vivo. Atualize conforme as decisões de stack forem tomadas.*
