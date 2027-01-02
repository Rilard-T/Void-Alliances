package com.voidalliances.core.model

import kotlinx.serialization.Serializable

/**
 * Косметическая экипировка игрока.
 *
 * Все поля — только визуальные ключи ассетов (текстуры/шейдеры). Сервер
 * сохраняет их и раздаёт другим клиентам, но боевые и экономические формулы
 * эти поля не читают. `null` означает «использовать дефолтный вид».
 *
 * Поля planetAtmoId, planetNightLightsId, planetOrbitalRingId применяются
 * кOwned-планетам игрока (атмосферы, ночные огни городов, орбитальные кольца/лифты).
 * Поля starSpectrumId, starCoronaId, binarySystemId, nebulaGlowId применяются
 * кOwned-звёздным системам (спектры звёзд, короны, двойные звёзды, свечение туманностей).
 */
@Serializable
data class CosmeticLoadout(
    val shipSkinId: String? = null,
    val engineTrailId: String? = null,
    val shieldVfxId: String? = null,
    val weaponVfxId: String? = null,
    val avatarFrameId: String? = null,
    val planetMonumentId: String? = null,
    val planetAtmosphereId: String? = null,
    val planetNightLightsId: String? = null,
    val planetOrbitalRingId: String? = null,
    val starSpectrumId: String? = null,
    val starCoronaId: String? = null,
    val binarySystemId: String? = null,
    val nebulaGlowId: String? = null
)

/**
 * Профиль игрока.
 *
 * @property createdAt — когда создан аккаунт (UTC-мс); 0 для старых сейвов,
 *   поэтому защита новичка по возрасту тогда не включается.
 * @property rookieShieldDisabledManually — игрок сам снял щит новичка
 *   (ручной тумблер); родная система защищена бессрочно и без щита.
 * @property voidCores — «пустотные ядра», зарабатываются квестами/событиями,
 *   тратятся на ускорение строек и другие игровые действия. Не покупаются
 *   за реальные деньги (это важно для отсутствия pay-to-win).
 * @property stellarCredits — премиальная валюта, зарезервированная ТОЛЬКО
 *   под косметику. Она не может ускорять стройки, увеличивать добычу или
 *   влиять на бой — это проверяется сервером на уровне API.
 */
@Serializable
data class PlayerProfile(
    val id: String,
    val nickname: String,
    /**
     * Пользовательское имя флагмана-авианосца. Пустая строка — дефолт для
     * старых сейвов и UI подставляет «ФЛАГМАН»; имя переживает перелёты,
     * потому что хранится в профиле, а не в привязке к планете.
     */
    val flagshipName: String = "",
    /**
     * Индивидуальные имена конкретных флагманов по их `flagshipId`
     * (`planetId:ShipType.id`, см. [FlagshipNames]).
     *
     * Карта нужна, чтобы переименование одного носителя не переименовывало
     * все флагманы империи. Пустая карта — безопасный дефолт для старых сейвов:
     * UI тогда показывает [flagshipName] или «ФЛАГМАН».
     */
    val flagshipNames: Map<String, String> = emptyMap(),
    /**
     * Состояние конкретных флагманов по их `flagshipId` (повреждение, ремонт,
     * ветеранский ранг). Пустая карта — безопасный дефолт для старых сейвов:
     * все носители считаются боеготовыми.
     */
    val flagshipConditions: Map<String, FlagshipCondition> = emptyMap(),
    /**
     * Именованные шаблоны предзагрузки флагмана (десант + эскорт).
     * Пустой список — безопасный дефолт для старых сейвов.
     */
    val flagshipTemplates: List<FlagshipLoadoutTemplate> = emptyList(),
    /**
     * Флагманы в орбитальном резерве профиля: носитель попадает сюда, когда
     * у игрока не осталось ни одной колонии. Пустой список — безопасный дефолт.
     */
    val flagshipReserve: List<FlagshipReserveEntry> = emptyList(),
    /**
     * Авто-маршруты грузовых транспортов между своими колониями.
     * Пустой список — безопасный дефолт для старых сейвов.
     */
    val cargoAutoRoutes: List<CargoAutoRoute> = emptyList(),
    val allianceTag: String? = null,
    val faction: Faction,
    val createdAt: Long = 0L,
    val rookieShieldDisabledManually: Boolean = false,
    val voidCores: Long = 0L,
    val stellarCredits: Long = 0L,
    val cosmetics: CosmeticLoadout = CosmeticLoadout(),
    /**
     * Забранные награды 7-шагового пролога по id шага. Пустое множество —
     * безопасный дефолт: старые сейвы получают трекер с нуля.
     */
    val claimedPrologueSteps: Set<String> = emptySet(),
    /** Игрок скрыл трекер пролога; `false` — безопасный дефолт для старых сейвов. */
    val prologueDismissed: Boolean = false,
    /**
     * Был ли хотя бы один вылет флота за всю империю. Сервер ставит `true` при
     * отправке любой миссии. Нужен прологу: шаг «разведка» остаётся выполненным
     * и после возврата флота на базу. `false` — безопасный дефолт старых сейвов.
     */
    val hasDispatchedFleet: Boolean = false,
    /** [V66a-1] Профиль управляется лёгким ИИ-тиком (бот-командующий). */
    val isAi: Boolean = false,
    /** [V66a-2] Накопленный опыт Уровня Командира; `0` — уровень 1 у старых сейвов. */
    val commanderXp: Long = 0L,
    /** [V66a-2] Уже выданные вехи Уровня Командира (номера уровней). */
    val claimedCommanderMilestones: Set<Int> = emptySet(),
    /** [V71b] Щит передышки игрока после попытки захвата ИИ (`8–12 ч`, дефолт `0L`). */
    val postAssaultShieldUntilMs: Long = 0L
)
