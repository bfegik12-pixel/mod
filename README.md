# Elemental Magic (Fabric 1.20.1)

Магия Огня / Льда / Молнии. Святилища спавнятся в мире, в сундуке — Книга Стихии (+ бутылочки опыта).
ПКМ по книге = овладеть стихией. Z — бесплатно, дальше X / C / V / F открываются по очереди за уровни опыта (3 / 6 / 10 / 15).

## Сборка
1. Установите JDK 17 и Gradle 8.5+ (или откройте папку в IntelliJ IDEA — она сама всё подтянет).
2. В папке проекта: `gradle build`
3. Готовый мод: `build/libs/elemental-magic-1.0.0.jar` (НЕ -sources).
4. Нужны: Minecraft 1.20.1, Fabric Loader 0.15+, Fabric API 0.92.2+1.20.1.

Если gradle-wrapper не нужен — можно скопировать папку `src` и `build.gradle`/`gradle.properties` в официальный шаблон fabric-example-mod 1.20.
