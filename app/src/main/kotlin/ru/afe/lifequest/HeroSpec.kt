package ru.afe.lifequest

/**
 * Declarative specification of a playable hero so UI, sprites, forms and arena weapons
 * do not rely on scattered `hero == 0` / `hero == 2` branches.
 */
internal data class HeroSpec(
    val id: Int,
    val name: String,
    val place: String,
    val forms: List<String>,
    val weapons: List<Weapon>,
    val sheetAsset: String,
    val sceneSlot: Int,
    val portraitRadius: Int,
    val portraitEyeY: Int,
    val spriteHalfWidth: Int,
    val spriteTopOffsetFactor: Float,
    val customCenters: Boolean,
    val constantMagicAura: Boolean,
    val migrationSkill: Int,
    val sceneAsset: String = "scenes.png",
    val centers: List<Int>? = null
) {
    fun attackTitle(stage:Int) = when(id) {
        7 -> listOf("Короткий меч","Катана","Клинок сёгуна")[stage]
        8 -> listOf("Искра","Пульсар","Звезда")[stage]
        else -> weapons[stage].title
    }

    fun spriteCenterX(pose: Int, sheetWidth: Int): Int =
        centers?.get(pose) ?: if (customCenters) 48 + 80 * pose else kotlin.math.round(sheetWidth * (pose + 0.5f) / 3f).toInt()
}

internal val heroSpecs = listOf(
    HeroSpec(
        id = 0,
        name = "Бодибилдер",
        place = "Горная долина",
        forms = listOf("Новичок", "Атлет", "Титан"),
        weapons = listOf(Weapon.FISTS, Weapon.BELL, Weapon.BAR),
        sheetAsset = "athlete.png",
        sceneSlot = 1,
        portraitRadius = 13,
        portraitEyeY = 12,
        spriteHalfWidth = 48,
        spriteTopOffsetFactor = -0.015f,
        customCenters = false,
        constantMagicAura = false,
        migrationSkill = 0
    ),
    HeroSpec(
        id = 2,
        name = "Студент",
        place = "Библиотека",
        forms = listOf("Студент", "Профессор", "Маг"),
        weapons = listOf(Weapon.BOOK, Weapon.FLASK, Weapon.SPELL),
        sheetAsset = "student.png",
        sceneSlot = 0,
        portraitRadius = 17,
        portraitEyeY = 23,
        spriteHalfWidth = 39,
        spriteTopOffsetFactor = 0f,
        customCenters = true,
        constantMagicAura = true,
        migrationSkill = 1
    ),
    HeroSpec(
        id = 5, name = "Лучница", place = "Изумрудная роща",
        forms = listOf("Разведчица", "Охотница", "Валькирия"),
        weapons = listOf(Weapon.ARROW, Weapon.FAN, Weapon.STAR),
        sheetAsset = "ranger.png", sceneSlot = 0, sceneAsset = "lands.png",
        portraitRadius = 21, portraitEyeY = 25, spriteHalfWidth = 39,
        spriteTopOffsetFactor = 0f, customCenters = false, centers = listOf(42,115,195),
        constantMagicAura = false, migrationSkill = 2
    ),
    HeroSpec(
        id = 6, name = "Кузнец", place = "Огненная кузня",
        forms = listOf("Ученик", "Кузнец", "Вулкан"),
        weapons = listOf(Weapon.HAMMER, Weapon.QUAKE, Weapon.LAVA),
        sheetAsset = "smith.png", sceneSlot = 1, sceneAsset = "lands.png",
        portraitRadius = 19, portraitEyeY = 23, spriteHalfWidth = 41,
        spriteTopOffsetFactor = 0f, customCenters = false, centers = listOf(44,124,206),
        constantMagicAura = false, migrationSkill = 3
    ),
    HeroSpec(7,"Ронин","Сумеречный перевал",listOf("Скиталец","Ронин","Сёгун"),
        listOf(Weapon.HAMMER,Weapon.QUAKE,Weapon.BAR),"athlete.png",1,12,17,28,0f,false,false,0),
    HeroSpec(8,"Провидица","Обитель звёзд",listOf("Искра","Оракул","Провидица"),
        listOf(Weapon.SPELL,Weapon.FAN,Weapon.STAR),"student.png",0,12,17,28,0f,false,false,1)
)

internal val heroesById: Map<Int, HeroSpec> = heroSpecs.associateBy { it.id }
internal val defaultHeroSpec: HeroSpec = heroesById.getValue(2)

internal fun heroSpec(hero: Int): HeroSpec = heroesById[hero] ?: defaultHeroSpec

internal val heroNames = heroSpecs.associate { it.id to it.name }
internal val places = heroSpecs.associate { it.id to it.place }
internal val forms = heroSpecs.first().forms
internal fun formsFor(hero: Int) = heroSpec(hero).forms
