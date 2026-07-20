# stalks-next

Esqueleto da **stack nova** do STalks (ver decisões em `../docs/INVENTARIO_MIGRACAO.md`, seção 0).

**Stack:** Kotlin + Compose Multiplatform (Desktop) · Smack 4.5 (engine XMPP mantido) · Coroutines/Flow ·
Koin (DI) · Gradle KTS. E2E OMEMO e demais features entram por fases.

## Estrutura

```
stalks-next/
├─ build.gradle.kts            # módulo app (Compose Desktop)
├─ settings.gradle.kts
├─ gradle/libs.versions.toml   # version catalog
└─ src/main/kotlin/com/stalks/
   ├─ Main.kt                  # entrypoint: inicia Koin + janela Compose
   ├─ di/AppModule.kt          # DI — substitui o SparkManager (service-locator estático)
   ├─ domain/
   │  ├─ Contact.kt            # modelo de contato + níveis de presença (imutável)
   │  ├─ ChatMessage.kt        # modelo de mensagem (imutável)
   │  └─ ChatTimes.kt          # tempos/agrupamento em java.time (porte do STalksTimes, thread-safe)
   ├─ settings/               # preferências persistidas + cifra de senhas (porte do LocalPreferences/Encryptor)
   │  ├─ Encryptor.kt          # AES-256-GCM (nonce SIV determinístico) — mesmo formato em disco do Spark
   │  ├─ PreferencesStore.kt   # .properties + LoginPreferences; senha por-JID cifrada (esquema antigo)
   │  └─ AppHome.kt            # ~/.stalks (home do usuário: settings, local.key, keystores)
   ├─ roster/RosterService.kt  # roster/presença como StateFlow (papel reativo do STalksWorkspace.reload)
   ├─ chat/ChatService.kt      # chat 1:1 reativo sobre chat2.ChatManager (mensagens como StateFlow)
   ├─ xmpp/
   │  ├─ XmppConfig.kt         # parâmetros de conexão (dado puro, sem Swing)
   │  ├─ XmppConnectionFactory.kt  # porte fiel de LoginUIPanel.retrieveConnectionConfiguration/configureConnectionTls
   │  ├─ TlsProvider.kt        # contrato de TLS + DefaultTlsProvider (PKIX padrão do JRE, fallback)
   │  ├─ XmppSession.kt        # ciclo de vida (papel do SessionManager) via coroutines + StateFlow
   │  ├─ ConnectionState.kt    # estado observável para a UI
   │  └─ tls/                  # TLS custom portado do Spark (trust store + exceções + client-cert + Direct TLS)
   │     ├─ SparkTlsProvider.kt      # binding padrão; porte de configureConnectionTls (STARTTLS + XEP-0368)
   │     ├─ SparkTrustManager.kt     # validação PKIX + exceções + self-signed + BasicConstraints
   │     ├─ SparkExceptionsTrustManager.kt  # aceita certs exemptados manualmente
   │     ├─ SparkSslContext.kt       # SSLContext (porte de SparkSSLContextCreator, opções BOTH/SERVER/CLIENT)
   │     ├─ HardenedSslSocketFactory.kt  # Direct TLS: restringe a TLS 1.2/1.3 + ciphers default
   │     ├─ CertificateStore.kt      # abstração dos KeyStores (default lê security/*.jks + cacerts do JRE)
   │     ├─ TlsSettings.kt           # toggles de validação (defaults iguais ao LocalPreferences antigo)
   │     ├─ CertUtil.kt / TlsWiring.kt  # helpers (self-signed, ordem da cadeia, DNS+porta 5223)
   │     └─ (test) SparkTlsTest.kt   # smoke tests de runtime contra os roots do cacerts
   ├─ chat/TranscriptStore.kt  # histórico: XML por-JID compatível com o Spark (import de transcripts/)
   ├─ muc/MucService.kt        # MUC (XEP-0045) reativo sobre MultiUserChatManager; reusa ActiveChat
   ├─ presence/               # rich-presence STalks (urn:stalks:activity via PEP)
   │  ├─ StalksActivity.kt     # ExtensionElement + Provider + publish/subscribe (porte + Kind.LISTENING)
   │  ├─ ProcessActivityDetector.kt  # jogos/reuniões via ProcessHandle (cross-platform, sem JNA)
   │  ├─ SpotifyNowPlaying.kt  # faixa do Spotify via título de janela (JNA, Windows)
   │  └─ ActivityService.kt    # orquestra detectores → publica próprio + assina contatos (StateFlow)
   └─ ui/
      ├─ App.kt                # raiz: login → workspace; roteia painel entre chat 1:1 e sala (MUC)
      ├─ WorkspaceScreen.kt    # contatos + rich-presence + seção de salas (entrar/abrir)
      ├─ ChatScreen.kt         # conversa estilo Discord (agrupamento + separador de dia) + envio (Enter)
      └─ Theme.kt              # paleta STalks como design tokens (não hardcoded)
```

## Fatia vertical existente (o que já foi construído)

1. **Login ponta-a-ponta:** Compose (estado) → XmppSession (coroutines, `Dispatchers.IO`) → XmppConnectionFactory → Smack.
2. **Lista de contatos reativa:** ao conectar, o `RosterService` expõe `StateFlow<List<Contact>>`; a `WorkspaceScreen`
   usa `LazyColumn` com `key`, então uma mudança de presença recompõe **só a linha afetada** — o oposto do
   `removeAll()`+recriação total do Swing (a maior dívida de performance mapeada).
3. **TLS extensível** via `TlsProvider` (default = TLS padrão do Smack; o custom entra sem tocar a factory).
4. **Stream Management religado** e mapeamento de erros de login portado.

## Como rodar

Requer JDK 21. O Gradle wrapper (8.11) **já está versionado** — não precisa de Gradle instalado:

```bash
cd stalks-next
./gradlew compileKotlin                     # compila (verde)
./gradlew test                              # roda os smoke tests (JUnit 5)
./gradlew run                               # roda o app (precisa de display)
./gradlew packageDistributionForCurrentOS   # gera instalador nativo (substitui o install4j)
```

Ou importe a pasta no IntelliJ (Gradle) e rode `com.stalks.MainKt`.

> ✅ **Status: compila verde, 20 testes (JUnit 5) passando** (JDK 21, Gradle 8.11, Compose 1.7.1, Smack 4.5.0-rc1).
> Se o seu JDK padrão for mais novo que 21, aponte o `JAVA_HOME` para um JDK 21 (o toolchain do build é 21).

## Próximos passos (backlog)

O **MVP enxuto está completo**: login + roster + chat 1:1 + MUC + presença + **transferência de arquivo** +
histórico + rich-presence STalks. O que resta é refino/paridade:

1. **Rodar e polir a UI**: `./gradlew run` num host com display; ajustar visual, recebimento/preview de arquivos
   (hoje a URL do upload chega como texto), lista de participantes de sala.
2. **Preferências — completar**: formulário avançado (porta/host/Direct TLS/securityMode) persistindo os demais campos; importador que aponte para o `spark.properties`/`local.key` do Spark antigo.
3. **TLS — completar a paridade**: importador dos KeyStores do Spark antigo (`security/*`), UI de gestão de certificados/exceções, e (se necessário) o download manual de CRL no caminho self-signed (hoje omitido — ver KDoc de `SparkTrustManager`).
4. **MUC — completar**: criar sala/config, participantes, convites, bookmarks (XEP-0048); histórico de sala persistido.
5. **E2E OMEMO** (deps já no catalog) e **Stream Management** já religado.

## Concluído do backlog
- ✅ **Build verde**: wrapper Gradle 8.11 gerado + `./gradlew compileKotlin` compila sem warnings (JDK 21); 20 testes JUnit 5.
- ✅ Esqueleto + fatia de login vertical.
- ✅ **TLS custom portado**: `SparkTlsProvider`/`SparkTrustManager`/`SparkSslContext`/`HardenedSslSocketFactory` (trust store + exceções + client-cert + Direct TLS XEP-0368); 6 testes.
- ✅ **Preferências persistidas + salvar senha**: `Encryptor` (AES-256-GCM, formato compatível com o Spark) + `PreferencesStore` (.properties); login pré-preenchido, salvar senha e auto-login; 5 testes.
- ✅ **Histórico**: `TranscriptStore` (XML por-JID compatível com o Spark, com import); `ChatService` carrega ao abrir e persiste ao anexar; 3 testes.
- ✅ **Rich-presence STalks**: `StalksActivity` (PEP `urn:stalks:activity`) + `ProcessActivityDetector` (jogos/reuniões) + `SpotifyNowPlaying` (JNA) + `ActivityService`; exibido na sidebar; 6 testes.
- ✅ **MUC (XEP-0045)**: `MucService` (entrar/abrir/enviar/sair) + seção de salas na sidebar; painel roteia entre chat 1:1 e sala.
- ✅ **Transferência de arquivo (XEP-0363)**: HTTP File Upload no chat 1:1 e MUC (botão 📎 → seletor nativo → upload → URL).
- ✅ Roster/presença como `StateFlow` + workspace reativo.
- ✅ Chat 1:1 reativo (`ChatService` + `ChatScreen`) com agrupamento estilo Discord e envio por Enter; `ChatTimes` em `java.time`.
