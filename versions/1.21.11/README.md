# RxStaff для Minecraft 1.21.11

Тот же мод, что в корне репозитория, перенесённый на Minecraft 1.21.11 (Fabric API 0.141.5+1.21.11, yarn 1.21.11+build.4).

Отличия от сборки 1.21.4 только во внутреннем API: ввод через `RxCompatScreen`, окна и HUD рисуются после кадра Minecraft (`Glintwein.addPostRenderListener`), метки над игроками идут через очередь команд мира, другая категория клавиш и события текста.

```
gradlew build
gradlew runClientGameTest -Ppreview
```
