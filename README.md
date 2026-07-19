# STalks

**STalks** (de **S**park + **Talks** — "conversar") é um cliente de mensagens instantâneas para desktop, multiplataforma, baseado em XMPP e voltado para uso corporativo/interno, integrando com o servidor [Openfire].

> ### Baseado no Spark
> O STalks é uma customização do **[Spark]**, o cliente XMPP open source da comunidade **[Ignite Realtime]**, distribuído sob a **Apache License 2.0**. Todo o núcleo XMPP, a base da aplicação e a maior parte do código são do Spark — o mérito da fundação do projeto é do Spark e da Ignite Realtime. O STalks apenas adiciona uma camada de interface e alguns recursos por cima dessa base. Veja [Créditos e licença](#créditos-e-licença).

## O que o STalks adiciona ao Spark

- **Interface moderna estilo Discord**: workspace com lista de contatos, avatares, presença ao vivo e busca.
- **Mini perfil** (ao clicar no seu usuário): banner, avatar, seletor de status inline e ações rápidas.
- **"Ouvindo Spotify"**: detecta a faixa tocando no Spotify (Windows) e a publica via XMPP User Tune (XEP-0118), aparecendo para os contatos — como no Discord.
- **Novo fluxo de adicionar contato**: digite o nome de usuário, o app valida a existência no servidor e adiciona com um clique.
- **Endurecimento de segurança**: senhas armazenadas com **AES-256-GCM** (chave por instalação) no lugar da chave 3DES fixa original; downloads de atualização/plugin apenas por HTTPS; correções de SSRF no preview de imagem, de injeção de argumentos e de verificação de TLS.

## Tecnologias

- Java 21, Swing + [FlatLaf](https://www.formdev.com/flatlaf/)
- Biblioteca XMPP [Smack](https://github.com/igniterealtime/Smack)
- Servidor recomendado: [Openfire]

## Rodar a partir do código

```bash
git clone https://github.com/LeonardoHGB/STalks.git
cd STalks
mvn verify
cd core
mvn exec:java
```

Para rodar pela IDE, execute a classe `org.jivesoftware.Spark` com a VM option `-Ddebug.mode=true`.

## Créditos e licença

O STalks é derivado do **Spark**, um projeto da comunidade **Ignite Realtime**:

- Spark: https://www.igniterealtime.org/projects/spark/
- Código-fonte original: https://github.com/igniterealtime/Spark
- Ignite Realtime: https://www.igniterealtime.org

O Spark é distribuído sob a **Apache License, Version 2.0**, e o STalks mantém a mesma licença (veja [`LICENSE.txt`](LICENSE.txt)). Este projeto não é afiliado nem endossado pela Ignite Realtime; é uma customização independente que reutiliza e credita o trabalho do Spark.

[Spark]: https://www.igniterealtime.org/projects/spark/
[Openfire]: https://www.igniterealtime.org/projects/openfire/
[Ignite Realtime]: https://www.igniterealtime.org
