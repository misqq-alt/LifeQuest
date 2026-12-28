package ru.afe.lifequest

/** Every even floor opens a new region. Higher cycles keep the accumulated difficulty. */
internal enum class Zone(val title: String, val bossName: String, val hint: String) {
    FOREST("Лесное святилище", "Каменный голем", "Выйди из круга удара и уклонись от камнепада."),
    FROST("Ледяной перевал", "Ледяной король", "Уходи от прыжка короля. Между лучами ледяного креста есть проходы."),
    VOLCANO("Жерло вулкана", "Лавовый дракон", "Уклоняйся от огненной дорожки вбок. После прыжка дракон открыт для атаки."),
    RUINS("Песчаные руины", "Фараон", "Пережди песчаную бурю между метками. После удара фараон меняет позицию."),
    GRAVE("Заброшенное кладбище","Некромант","Уничтожай воскрешённых воинов, пока хозяин готовит новый призыв."),
    MARSH("Ядовитые болота","Гигантская жаба","Отходи от зелёных луж. Яд остаётся даже после прыжка."),
    MILL("Механический завод","Паровой колосс","Мины взрываются по очереди. Уйди с линии лазера до вспышки."),
    KEEP("Проклятый замок","Вампир","Вампир лечится от твоих ран. Используй рывок во время выпада."),
    VOID("Космическая бездна","Пожиратель миров","Гравитация меняет направление. Следи за кольцами и оставь рывок для смены полюсов.");

    val firstFloor get() = maxOf(1, ordinal * 2)

    // Each wave includes a scout, a flanker, a heavy and a boss, in that order.
    val roster: List<Kind> by lazy { Kind.entries.filter { it.zone == this }.sortedBy { it.slot } }

    companion object {
        fun forFloor(floor: Int) = entries[(floor.coerceAtLeast(1) / 2) % entries.size]
    }
}

internal enum class Kind(
    val zone: Zone,
    val slot: Int,
    val radius: Float,
    val health: Float,
    val pace: Float,
    val contact: Int
) {
    SLIME(Zone.FOREST, 0, 11f, 27f, 43f, 9),
    BAT(Zone.FOREST, 1, 15f, 44f, 65f, 13),
    GUARD(Zone.FOREST, 2, 18f, 69f, 32f, 18),
    GOLEM(Zone.FOREST, 3, 45f, 470f, 38f, 34),

    WOLF(Zone.FROST, 0, 12f, 24f, 43f, 10),
    WISP(Zone.FROST, 1, 14f, 37f, 60f, 12),
    YETI(Zone.FROST, 2, 19f, 75f, 29f, 19),
    FROST_KING(Zone.FROST, 3, 42f, 448f, 36f, 30),

    IMP(Zone.VOLCANO, 0, 12f, 28f, 47f, 11),
    PHOENIX(Zone.VOLCANO, 1, 15f, 43f, 52f, 12),
    BRUTE(Zone.VOLCANO, 2, 20f, 80f, 31f, 21),
    DRAGON(Zone.VOLCANO, 3, 44f, 500f, 42f, 36),

    SCARAB(Zone.RUINS, 0, 11f, 26f, 56f, 10),
    COBRA(Zone.RUINS, 1, 14f, 40f, 57f, 15),
    MUMMY(Zone.RUINS, 2, 18f, 78f, 35f, 19),
    PHARAOH(Zone.RUINS, 3, 42f, 485f, 40f, 32),
    SKULL(Zone.GRAVE,0,12f,26f,44f,12), GHOST(Zone.GRAVE,1,14f,38f,57f,15),
    REAPER(Zone.GRAVE,2,18f,76f,35f,19), NECRO(Zone.GRAVE,3,42f,455f,34f,32),
    SPORE(Zone.MARSH,0,12f,29f,39f,12), FLY(Zone.MARSH,1,14f,34f,58f,14),
    TOAD(Zone.MARSH,2,18f,75f,30f,20), FROG(Zone.MARSH,3,42f,510f,35f,33),
    GEAR(Zone.MILL,0,12f,27f,44f,12), DRONE(Zone.MILL,1,14f,38f,56f,14),
    TANK(Zone.MILL,2,19f,84f,29f,21), COLOSSUS(Zone.MILL,3,43f,515f,32f,35),
    SCAMP(Zone.KEEP,0,12f,26f,46f,12), RAVEN(Zone.KEEP,1,14f,36f,61f,14),
    KNIGHT(Zone.KEEP,2,19f,79f,33f,19), VAMPIRE(Zone.KEEP,3,42f,445f,40f,31),
    EYE(Zone.VOID,0,12f,26f,43f,12), COMET(Zone.VOID,1,14f,41f,58f,14),
    ORBIT(Zone.VOID,2,19f,73f,32f,20), DEVOURER(Zone.VOID,3,44f,520f,34f,34);

    val boss get() = slot == 3
}
