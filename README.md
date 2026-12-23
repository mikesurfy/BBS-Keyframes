# BBS -> After Effects Camera Exporter (NeoForge 1.21.1)

Compatível com `bbs-2.7-1.21.1.jar` (rodando no NeoForge 1.21.1 via Sinytra Connector + Forgified Fabric API).

## Como gerar o `.jar` SEM instalar nada no seu PC (1 minuto)

1. Crie um repositório (pode ser privado) no GitHub.
2. Envie os arquivos extraídos deste `.zip` (incluindo a pasta `.github/`).
3. Abra a aba **Actions** do repositório — o workflow **Build NeoForge 1.21.1 Mod (.jar)** vai rodar automaticamente.
4. Ao terminar (~1 min), clique no build concluído e baixe o `.jar` em **Artifacts -> bbs-ae-export-neoforge-1.21.1-jar**.

## Como compilar localmente no seu PC

Com JDK 21 e Gradle instalados:
```bash
gradle build
```
O `.jar` final ficará em `build/libs/bbs-ae-export-neoforge-1.21.1-1.0.0.jar`.

## Como usar no jogo

- Ao renderizar um vídeo no BBS, o mod exporta automaticamente um `.jsx` sincronizado em `.minecraft/bbs_ae_exports/`.
- Suporta Motion Blur do BBS automaticamente (captura 1 keyframe por frame final do vídeo).
- Comandos disponíveis: `/bbsae start`, `/bbsae stop [nome]`, `/bbsae null <nome>`, `/bbsae scale <px>`, `/bbsae auto true|false`, `/bbsae invertroll true|false`, `/bbsae origin`.
