package com.voidalliances.app.ui

import com.voidalliances.core.balance.BalanceConfig
import com.voidalliances.core.economy.Economy
import com.voidalliances.core.economy.PlanetBuildingRules
import com.voidalliances.core.model.BuildingSlot
import com.voidalliances.core.model.BuildingType
import com.voidalliances.core.model.Faction
import com.voidalliances.core.model.Planet
import com.voidalliances.core.model.summarizeBarracksQueue
import com.voidalliances.app.ui.hud.HudGlyph
import com.voidalliances.app.ui.hud.HudIcons
import com.voidalliances.app.ui.hud.HudAssetBg
import com.voidalliances.app.ui.hud.HudAssets
import com.voidalliances.app.ui.hud.LocalHudChromeV41
import com.voidalliances.app.ui.hud.TunerTarget
import com.voidalliances.app.ui.hud.tunerTarget
import com.voidalliances.core.tech.TechTreeState
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * [17a] Правая часть Split-экрана БАЗЫ: закреплённая тактическая панель
 * колонии. Шапка и вкладки не скроллятся, содержимое вкладки живёт ниже.
 *
 * - ПОСТРОЙКИ: единый список слотов (уровень, прогресс стройки, целостность).
 *   Тап по слоту открывает карточку слота прямо здесь, с кнопкой «← СЛОТЫ».
 * - ФЛОТ: орбита и логистика этой колонии (`fleetContent`).
 * - ИНФО: экономика, ПВО, варп-маяк, ремонт, повтор боя (`infoContent`).
 *
 * `infoContent` владеет прокруткой сам (LazyColumn внутри), поэтому панель
 * не оборачивает его во второй `verticalScroll`.
 */
@Composable
fun PlanetBaseSplitPanel(
    planet: Planet,
    faction: Faction,
    accent: Color,
    now: Long,
    selectedTab: BasePlanetTab,
    onTabSelect: (BasePlanetTab) -> Unit,
    selectedSlotId: Int?,
    onSlotSelect: (Int?) -> Unit,
    modifier: Modifier = Modifier,
    techTree: TechTreeState = TechTreeState(),
    fleetContent: @Composable () -> Unit = {},
    infoContent: @Composable () -> Unit = {},
    slotDetailContent: @Composable (BuildingSlot) -> Unit = {},
    balanceConfig: BalanceConfig = BalanceConfig.default(),
    /** [V27-07] Компактные действия прямо в строке слота списка `СЛОТЫ`. */
    onSpeedUpSlot: (BuildingSlot) -> Unit = {},
    onUpgradeSlot: (BuildingSlot) -> Unit = {},
    /** [V43] Закреплённая кнопка `УЛУЧШИТЬ` под содержимым слота. */
    onStartUpgrade: ((BuildingSlot, BuildingType) -> Unit)? = null,
    /** [V63a] Быстрое перелистывание колоний `<` / `>` в шапке БАЗЫ. */
    onPrevColony: (() -> Unit)? = null,
    onNextColony: (() -> Unit)? = null,
    /** [V62e-6b] Тап по заголовку колонии сразу открывает окно ИМПЕРИИ поверх панели. */
    onOpenEmpire: (() -> Unit)? = null,
    /** [V62e-7b] Кнопка «✕» в шапке сразу закрывает планету и возвращает в СИСТЕМУ. */
    onClosePanel: (() -> Unit)? = null,
    /** [V63k] Истина, если апгрейд ШТАБА (`3 → 4`) снимет активный щит новичка. */
    rookieShieldLiftsOnHqUpgrade: Boolean = false,
) {
    val selectedSlot = selectedSlotId?.let { planet.slot(it) }
    val v41 = LocalHudChromeV41.current
    val tuner = com.voidalliances.app.ui.hud.LocalHudTuner.current
    val drawerTune = tuner.planetDrawer
    val drawerGlobal = tuner.globalHudScale.coerceIn(0.70f, 1.40f)
    // [V62e-4b] Панель БАЗЫ занимает всю выделенную ширину (42–46% экрана,
    // ориентир 340–380 dp) без внутреннего сжатия 0.92: «ЛАБОРАТОРИЯ»,
    // «ТОРГОВЫЙ ПОСТ» и «ОРБИТАЛЬНАЯ ОБОРОНА» помещаются без троеточий.
    // Ширина и отступы привязаны к реальным BoxWithConstraints.maxWidth / maxHeight
    // (в активной LocalDensity, включая hudScale = 90% / 100% / 110%).
    BoxWithConstraints(
        modifier = modifier,
        contentAlignment = Alignment.CenterEnd,
    ) {
        val safeEnd = 6.dp
        val safeTop = 3.dp
        val safeBottom = 3.dp
        val availWidth = (maxWidth - safeEnd).coerceAtLeast(180.dp)
        val availHeight = (maxHeight - safeTop - safeBottom).coerceAtLeast(160.dp)
        val drawerWidth = (
            if (drawerTune.width > 0f) drawerTune.width.dp else availWidth
            ).coerceIn(
            180.dp.coerceAtMost(availWidth),
            availWidth,
        )
        val compact = availHeight < 310.dp
        val narrowDrawer = drawerWidth < 295.dp
        // [V61] Даём шторке свободно ехать за пальцем в обе стороны (`✋` 1-в-1),
        // но не выкидываем её целиком за край экрана.
        val clampedOffsetX = (tuner.planetDrawerOffsetX + drawerTune.offsetX)
            .coerceIn(-availWidth.value * 0.6f, availWidth.value * 0.6f).dp
        val clampedOffsetY = (tuner.planetDrawerOffsetY + drawerTune.offsetY)
            .coerceIn(-availHeight.value * 0.5f, availHeight.value * 0.5f).dp
        val panelChamfer = 8.dp
        val panelShape = remember {
            CutCornerShape(topStart = panelChamfer, topEnd = 3.dp, bottomEnd = 6.dp, bottomStart = 3.dp)
        }
        // [V62e-7b] Плотное стекло ~0.94: нижний док не просвечивает сквозь панель БАЗЫ.
        val glassTop = VisorColors.PanelGlassTop.copy(alpha = (0.94f * drawerTune.bgAlpha.coerceIn(0f, 1f)).coerceIn(0f, 1f))
        val glassBottom = VisorColors.PanelGlassBottom.copy(alpha = (0.94f * drawerTune.bgAlpha.coerceIn(0f, 1f)).coerceIn(0f, 1f))
        val cyanFrame = VisorColors.TabActiveBorder
        val steelEdge = VisorColors.PanelBorder

        Box(
            Modifier
                .padding(top = safeTop, bottom = safeBottom, end = safeEnd)
                .width(drawerWidth)
                .then(
                    if (drawerTune.height > 0f) Modifier.height(drawerTune.height.dp)
                    else Modifier.fillMaxHeight(),
                )
                .offset(x = clampedOffsetX, y = clampedOffsetY)
                .graphicsLayer {
                    alpha = drawerTune.alpha
                    val s = (drawerTune.scale * drawerGlobal).coerceIn(0.2f, 3f)
                    scaleX = s
                    scaleY = s
                }
                .drawBehind {
                    val glow = (drawerTune.glowAlpha / 0.5f).coerceIn(0f, 2f)
                    if (glow > 0.01f) {
                        drawRect(
                            color = Color(0xFF5C7F96).copy(alpha = (0.12f * glow).coerceIn(0f, 0.4f)),
                            topLeft = Offset(-5.dp.toPx(), -5.dp.toPx()),
                            size = androidx.compose.ui.geometry.Size(
                                size.width + 10.dp.toPx(),
                                size.height + 10.dp.toPx(),
                            ),
                        )
                    }
                }
                .clip(panelShape)
                .then(
                    if (drawerTune.borderAlpha > 0.001f) {
                        Modifier.border(
                            1.dp,
                            steelEdge.copy(alpha = drawerTune.borderAlpha.coerceIn(0f, 1f)),
                            panelShape,
                        )
                    } else {
                        Modifier
                    },
                )
                .tunerTarget(TunerTarget.PLANET_DRAWER)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {},
                ),
        ) {
            // [V60b] Живой переключатель: PNG `hud_panel_frame_bg` / стекло Compose.
            // [V61] `bgAlpha` — альфа подложки, `bgScaleX/Y` — только масштаб
            // подложки/PNG, без искажения текста и иконок.
            Box(
                Modifier
                    .matchParentSize()
                    .graphicsLayer {
                        scaleX = drawerTune.bgScaleX.coerceIn(0.50f, 2.00f)
                        scaleY = drawerTune.bgScaleY.coerceIn(0.50f, 2.00f)
                    }
                    .clip(panelShape),
            ) {
                Box(
                    Modifier
                        .matchParentSize()
                        .background(Brush.verticalGradient(listOf(glassTop, glassBottom))),
                )
                if (drawerTune.useAsset) {
                    HudAssetBg(
                        HudAssets.PanelFrameBg,
                        Modifier.matchParentSize(),
                        alpha = drawerTune.bgAlpha,
                        contentScale = ContentScale.FillBounds,
                    )
                }
            }
            val innerPadH = (tuner.planetDrawerPaddingDp.coerceIn(7f, 9f) + drawerTune.paddingH)
                .coerceAtLeast(0f).dp
            val innerPadV = (tuner.planetDrawerPaddingDp * 0.35f + drawerTune.paddingV)
                .coerceAtLeast(4f).dp
            val framePadding = PaddingValues(
                start = innerPadH,
                end = innerPadH,
                top = innerPadV,
                bottom = innerPadV,
            )
            // [V61] Контент и подложка — разные слои: подложка остаётся на месте
            // (только `bgScaleX/Y`/`bgAlpha`), а `contentOffsetX/Y` двигает
            // исключительно тексты, иконки и строки внутри шторки.
            Box(
                Modifier
                    .matchParentSize()
                    .offset(
                        x = drawerTune.contentOffsetX.dp,
                        y = drawerTune.contentOffsetY.dp,
                    ),
            ) {
            Column(
                Modifier
                    .fillMaxSize()
                    .padding(framePadding),
                verticalArrangement = Arrangement.spacedBy(
                    ((if (compact) 2f else 3f) + drawerTune.gap * 0.5f).coerceAtLeast(0f).dp,
                ),
            ) {
                PlanetBaseHeader(
                    planet = planet,
                    faction = faction,
                    onPrevColony = onPrevColony,
                    onNextColony = onNextColony,
                    onOpenEmpire = onOpenEmpire,
                    onClosePanel = onClosePanel,
                )
                Box(Modifier.fillMaxWidth().height(1.dp).background(VisorColors.Divider))
                // [V59b] Скошенные табы СЛОТЫ | ФЛОТ | ИНФО с ярким циановым свечением активной вкладки.
                BasePlanetChamferTabs(
                    labels = BasePlanetTab.values().map { it.title },
                    selected = selectedTab.ordinal,
                    onSelect = { index -> onTabSelect(BasePlanetTab.values()[index]) },
                    textScale = tuner.panelTitleTextScale.coerceIn(0.85f, 1.12f),
                    modifier = Modifier.fillMaxWidth(),
                )
                val hideProductionForSlotDetail = selectedTab == BasePlanetTab.BUILDINGS && selectedSlot != null
                if ((!compact || v41) && !hideProductionForSlotDetail) {
                    val production = Economy.productionPerSecond(planet, faction, balanceConfig, techTree)
                    val hour = Economy.SECONDS_PER_HOUR
                    // [V62e-6b] ОДНА горизонтальная строка из двух компактных
                    // стеклянных ячеек: «ДОБЫЧА» слева | «СКЛАД» справа.
                    val metricStyle = VisorType.micro.copy(
                        fontSize = 8.sp,
                        lineHeight = 10.sp,
                        fontWeight = FontWeight.Medium,
                        letterSpacing = 0.2.sp,
                    )
                    val cellShape = CutCornerShape(5.dp)
                    val cellBaseModifier = Modifier
                        .background(
                            Brush.verticalGradient(
                                listOf(
                                    VisorColors.ActionFillTop.copy(alpha = 0.86f),
                                    VisorColors.ActionFillBottom.copy(alpha = 0.86f),
                                ),
                            ),
                            cellShape,
                        )
                        .border(1.dp, VisorColors.PanelBorder.copy(alpha = 0.75f), cellShape)
                        .padding(horizontal = 5.dp, vertical = 2.dp)
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(
                            modifier = Modifier.weight(1f).then(cellBaseModifier),
                            horizontalArrangement = Arrangement.spacedBy(3.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            HudGlyph(HudIcons.Pickaxe, 9.dp, cyanFrame)
                            VisorText("ДОБЫЧА", style = metricStyle, color = cyanFrame, maxLines = 1, softWrap = false)
                            Row(
                                Modifier.weight(1f),
                                horizontalArrangement = Arrangement.spacedBy(2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                HudGlyph(HudIcons.Metal, 8.dp, VisorColors.Metal)
                                VisorText("+${formatAmount(production.metal * hour)}", style = metricStyle, color = VisorColors.Metal, maxLines = 1, softWrap = false)
                                HudGlyph(HudIcons.Fuel, 8.dp, VisorColors.Gas)
                                VisorText("+${formatAmount(production.gas * hour)}", style = metricStyle, color = VisorColors.Gas, maxLines = 1, softWrap = false)
                                HudGlyph(HudIcons.Crystal, 8.dp, VisorColors.Crystals)
                                VisorText("+${formatAmount(production.crystals * hour)}", style = metricStyle, color = VisorColors.Crystals, maxLines = 1, softWrap = false)
                            }
                        }

                    }
                }
                when (selectedTab) {
                    BasePlanetTab.BUILDINGS -> {
                        if (selectedSlot != null) {
                            PlanetBaseSlotDetail(
                                planet = planet,
                                selectedSlot = selectedSlot,
                                accent = accent,
                                v41 = v41,
                                steelEdge = steelEdge,
                                balanceConfig = balanceConfig,
                                slotDetailContent = slotDetailContent,
                                onSlotSelect = onSlotSelect,
                                onStartUpgrade = onStartUpgrade,
                                rookieShieldLiftsOnHqUpgrade = rookieShieldLiftsOnHqUpgrade,
                            )
                        } else {
                            Column(
                                Modifier
                                    .fillMaxWidth()
                                    .weight(1f)
                                    .drawWithContent {
                                        drawContent()
                                        val fade = 18.dp.toPx().coerceAtMost(size.height * 0.30f)
                                        if (fade > 0f) {
                                            drawRect(
                                                brush = Brush.verticalGradient(
                                                    colors = listOf(Color.Transparent, Color(0xFF0D1B28).copy(alpha = 0.92f)),
                                                    startY = size.height - fade,
                                                    endY = size.height,
                                                ),
                                                topLeft = Offset(0f, size.height - fade),
                                                size = androidx.compose.ui.geometry.Size(size.width, fade),
                                            )
                                        }
                                    }
                                    .verticalScroll(rememberScrollState())
                                    .padding(bottom = 22.dp),
                                verticalArrangement = Arrangement.spacedBy(3.dp),
                            ) {
                                // [V65h-2] Видимые слоты планеты: без фантомных пустых сверх лимита
                                // (`5 / 6 / 8`), построенные здания сверху, свободные слоты блоком снизу.
                                val visibleSlotIds = PlanetBuildingRules.visibleSlotIds(planet).toSet()
                                val visibleSlots = planet.slots
                                    .filter { it.slotId in visibleSlotIds }
                                    .sortedWith(compareBy({ it.type == null && !it.isUpgrading }, { it.slotId }))
                                visibleSlots.forEach { slot ->
                                    BaseSlotRow(
                                        planet = planet,
                                        slot = slot,
                                        now = now,
                                        accent = cyanFrame,
                                        techTree = techTree,
                                        balanceConfig = balanceConfig,
                                        compact = compact,
                                        narrowDrawer = narrowDrawer,
                                        onClick = { onSlotSelect(slot.slotId) },
                                        onSpeedUp = { onSpeedUpSlot(slot) },
                                        onUpgrade = {
                                            // [V63k] При апгрейде ШТАБА 3 → 4, снимающем щит новичка,
                                            // открываем карточку слота с предупреждением до старта.
                                            if (slot.type == BuildingType.HQ && rookieShieldLiftsOnHqUpgrade) {
                                                onSlotSelect(slot.slotId)
                                            } else {
                                                onUpgradeSlot(slot)
                                            }
                                        },
                                        rookieShieldLiftsOnHqUpgrade = rookieShieldLiftsOnHqUpgrade,
                                    )
                                }
                                if (planet.shipBuildQueue.isNotEmpty() || planet.troopBuildQueue.isNotEmpty()) {
                                    Box(Modifier.fillMaxWidth().height(1.dp).background(steelEdge.copy(alpha = 0.38f)))
                                    VisorText("ПРОИЗВОДСТВО", style = VisorType.micro, color = VisorColors.TextPrimary)
                                    planet.shipBuildQueue.forEach { order ->
                                        VisorText(
                                            "${order.shipType.hull.displayName} ${order.shipType.tier.name} × " +
                                                "${order.remainingCount} · ${formatDuration(order.completesAt - now)}",
                                            style = VisorType.micro,
                                            color = VisorColors.VesperaAccent,
                                            maxLines = 2,
                                        )
                                    }
                                    summarizeBarracksQueue(planet.troopBuildQueue, now).forEach { group ->
                                        VisorText(
                                            "${group.troopType.displayName} × ${group.count} · ${formatQueueMmSs(group.nextRemainingSec)}",
                                            style = VisorType.micro,
                                            color = VisorColors.VesperaAccent,
                                            maxLines = 2,
                                        )
                                    }
                                }
                            }
                        }
                    }
                    BasePlanetTab.FLEET -> {
                        val fleetScroll = rememberScrollState()
                        Box(Modifier.fillMaxWidth().weight(1f).clipToBounds()) {
                            Column(
                                Modifier
                                    .fillMaxSize()
                                    .verticalScroll(fleetScroll)
                                    .padding(bottom = 12.dp),
                                verticalArrangement = Arrangement.spacedBy(5.dp),
                            ) {
                                fleetContent()
                            }
                            androidx.compose.animation.AnimatedVisibility(
                                visible = fleetScroll.canScrollForward,
                                enter = androidx.compose.animation.fadeIn(tween(150)),
                                exit = androidx.compose.animation.fadeOut(tween(150)),
                                modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth(),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(22.dp)
                                        .background(
                                            Brush.verticalGradient(
                                                listOf(
                                                    Color.Transparent,
                                                    VisorColors.PanelGlassBottom.copy(alpha = 0.94f),
                                                ),
                                            ),
                                        ),
                                    contentAlignment = Alignment.BottomCenter,
                                ) {
                                    VisorText(
                                        "▾",
                                        style = VisorType.micro,
                                        color = VisorColors.AccentHighlight.copy(alpha = 0.96f),
                                        modifier = Modifier.padding(bottom = 1.dp),
                                    )
                                }
                            }
                        }
                    }
                    BasePlanetTab.INFO -> {
                        Box(Modifier.fillMaxWidth().weight(1f)) {
                            infoContent()
                        }
                    }
                }
            }
            }
        }
    }
}
