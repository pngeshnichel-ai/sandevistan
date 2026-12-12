# Правила разработки мода (Cyberpunk Fabric 26.2)

## Стек и окружение
- Платформа: Fabric Loader / Fabric API под Minecraft 26.2, Java 21+.
- Сборка и запуск: `./gradlew build`. Не запускай Gradle параллельно, если он уже занят.
- Всегда проверяй актуальные сигнатуры классов и методов Minecraft 26.2 перед использованием.

## Архитектура мода
- Слоты киберимплантов: голова (Head), спина (Back — Sandevistan), руки (Arms), ноги (Legs).
- Существующие импланты: Sandevistan (замедление времени + эффекты киберпсихоза), Kiroshi Optics (сканер и подсветка сущностей), Укреплённые лодыжки и Связки Лироя.
- Весь UI и внутриигровые тексты в `ru_ru.json` пиши на грамотном русском языке в стилистике Cyberpunk 2077.

## Ограничения для агента
- Перед крупными изменениями в нескольких файлах сначала показывай план действий.
- Не удаляй существующие ассеты, звуки и текстуры без явного подтверждения.

## Структура кода и ключевые пути

### Точки входа и регистрация (`src/main/java/com/smi7i/sandevistan/`)
- `src/main/java/com/smi7i/sandevistan/Sandevistan.java` — основная точка входа (`ModInitializer`), вызывает `ModItems.init()`, `ModBlocks.init()`, `ModSounds.init()`.
- `src/main/java/com/smi7i/sandevistan/ImplantInit.java` — вторая точка входа (`ModInitializer`): регистрация `ModAttachments`, сетевых payload-ов (`ActionPayload`, `StatePayload`, `ActiveUsersPayload`, `FreezePayload`, `LegJumpPayload`, `LegDashPayload`) и серверных обработчиков имплантов и меха.
- `src/main/java/com/smi7i/sandevistan/ModItems.java` — регистрация предметов (`SANDEVISTAN`, `KIROSHI_OPTICS`, `FORTIFIED_ANKLES`, `LEEROY_LIGAMENT_SYSTEM`) и добавление во вкладку `CreativeModeTabs.COMBAT`.
- `src/main/java/com/smi7i/sandevistan/ModBlocks.java` — регистрация блоков (`SKY_SHARD`, `SKY_SHARD_FLIP`) и предмета блока.
- `src/main/java/com/smi7i/sandevistan/ModSounds.java` — регистрация всех `SoundEvent` мода (`assets/sandevistan/sounds.json`).

### Слоты киберимплантов (кибердеки) и серверная логика
- `src/main/java/com/smi7i/sandevistan/ModAttachments.java` — `AttachmentType` для слотов имплантов (`IMPLANT`, `HEAD_IMPLANT`, `ARMS_IMPLANT`, `LEGS_IMPLANT`) с синхронизацией игрокам и сохранением при смерти, а также аттачменты состояния меха.
- `src/main/java/com/smi7i/sandevistan/ImplantSlot.java` — `Slot` для 4 слотов киберимплантов в инвентаре (`MENU_INDEX = 46` Back, `47` Head, `48` Arms, `49` Legs; `Kind.BACK/HEAD/ARMS/LEGS`) и `TagKey<Item>` (`implants`, `head_implants`, `arms_implants`, `legs_implants`).
- `src/main/java/com/smi7i/sandevistan/ImplantContainer.java` — `Container` на 4 слота поверх `ModAttachments`.
- `src/main/java/com/smi7i/sandevistan/SandevistanManager.java`, `TimeDilation.java`, `FortifiedAnklesServer.java`, `LeeroyLigamentServer.java` — серверная логика замедления времени и способностей имплантов.
- `src/main/java/com/smi7i/sandevistan/mech/` — серверная логика костюма-меха (`MechManager.java`, `MechSuitEntity.java`, способности и сетевые payload-ы).

### Миксины (`src/main` и `src/client`)
- `src/main/resources/sandevistan.mixins.json` и `src/main/java/com/smi7i/sandevistan/mixin/`:
  - Слоты инвентаря: `InventoryMenuMixin.java`, `ServerCreativeImplantMixin.java`, `AbstractContainerMenuInvoker.java`.
  - Замедление времени и мех: `TickRateManagerMixin.java`, `AvatarMechDimensionsMixin.java`, `LivingEntityDamageMixin.java`, `LivingEntityPushMixin.java`.
- `src/client/resources/sandevistan.client.mixins.json` и `src/client/java/com/smi7i/sandevistan/mixin/client/`:
  - Клиентский UI слотов/инвентаря: `InventoryScreenMixin.java`, `CreativeModeInventoryScreenMixin.java`, `AbstractContainerScreenMixin.java`, `AbstractContainerScreenAccessor.java`, `SlotAccessor.java`, `GuiDeathScreenMixin.java`.
  - Рендер, камера, ввод и звук: `AvatarRendererMixin.java`, `AvatarRendererExtractMixin.java`, `AvatarRendererMechLiftMixin.java`, `LivingEntityRendererMixin.java`, `PlayerModelMechMixin.java`, `ItemInHandRendererMixin.java`, `KiroshiEntityGlowMixin.java`, `LevelExtractorMixin.java`, `GameRendererMixin.java`, `CameraMixin.java`, `KeyboardInputMixin.java`, `LocalPlayerMixin.java`, `MouseHandlerMixin.java`, `MinecraftMixin.java`, `SoundEngineMixin.java`, `ParticleEngineMixin.java`.

### Клиент, UI и рендер (`src/client/java/com/smi7i/sandevistan/client/`)
- `src/client/java/com/smi7i/sandevistan/client/SandevistanClient.java`, `SandevistanInputClient.java` — клиентские точки входа (`ClientModInitializer`), бинды и клиентские сетевые обработчики.
- `src/client/java/com/smi7i/sandevistan/client/ImplantSlotUi.java` — отрисовка слотов имплантов в инвентаре.
- `src/client/java/com/smi7i/sandevistan/client/ImplantBackLayer.java`, `FortifiedAnklesRenderer.java`, `KiroshiScanRenderer.java`, `LeeroyDashRenderer.java` — рендер имплантов на модели игрока и их визуальных эффектов.
- `src/client/java/com/smi7i/sandevistan/client/SandevistanAfterimages.java`, `AfterimageRenderState.java`, `SandevistanWorldPass.java`, `GlowRender.java`, `HoloUi.java`, `Holo3D.java`, `SandevistanHud.java`, `SandevistanBars.java`, `SandevistanGlitchHud.java`, `MemoryDefragScreen.java`, `SandevistanConfigScreen.java` — HUD, экраны и постобработка/эффекты мира.
- `src/client/java/com/smi7i/sandevistan/client/mech/` — модель, рендер и HUD меха (`MechSuitRenderer.java`, `MechModel.java`, `MechWornLayer.java`, `MechCockpitHud.java`, `MechLifeHud.java`, `MechFx.java`).
- `src/client/java/com/smi7i/sandevistan/client/compat/` — интеграции (`EmfCompat.java`, `ModMenuCompat.java`).

### Ресурсы и данные (`src/main/resources/`)
- `src/main/resources/fabric.mod.json` — манифест мода и объявление entrypoints (`main`, `client`, `modmenu`) и конфигов миксинов.
- `src/main/resources/data/sandevistan/tags/item/` — теги слотов (`implants.json`, `head_implants.json`, `arms_implants.json`, `legs_implants.json`).
- `src/main/resources/assets/sandevistan/lang/ru_ru.json` — русская локализация UI и предметов.