package com.voidalliances.core.render

import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * [V43] Жёсткие проверки `SystemCameraController`.
 *
 * Каждый переход прогоняется шагом 16 мс (один кадр при 60 FPS). Соседние
 * кадры не имеют права прыгать, а наклон на `БАЗЕ` не может выйти из
 * коридора `[-22°, +22°]`.
 */
class SystemCameraControllerTest {

    private class FakeScene : CameraScene {
        override fun planetCenter(planetId: String): CameraVec = when (planetId) {
            "baseA" -> CameraVec(4f, 0f, 0.5f)
            "baseB" -> CameraVec(-3.2f, 0f, 5.4f)
            "home" -> CameraVec(0.8f, 0f, -4.2f)
            else -> CameraVec.ZERO
        }

        override fun planetRadius(planetId: String): Float = 0.8f

        override fun fleetPosition(fleetId: String): CameraVec =
            if (fleetId == "fleet-1") CameraVec(6f, 0f, -2f) else CameraVec.ZERO

        override fun overviewDistance(): Float = 9.375f
    }

    private val scene = FakeScene()

    private fun runTransition(
        name: String,
        controller: SystemCameraController,
        next: CameraGoal,
        frames: Int = 80,
    ) {
        val before = controller.pose
        controller.setGoal(next)
        // Первый кадр перехода равен последнему кадру прошлого состояния.
        assertEquals(before, controller.pose, "$name: цель не должна менять позу до шага")
        var previous = controller.pose
        var maxPosition = 0f
        var maxDistance = 0f
        var maxBlend = 0f
        repeat(frames) {
            controller.step(16L)
            val current = controller.pose
            assertSmooth(name, previous, current)
            maxPosition = maxOf(maxPosition, positionDelta(previous, current))
            maxDistance = maxOf(maxDistance, abs(current.distance - previous.distance))
            maxBlend = maxOf(maxBlend, abs(current.baseBlend - previous.baseBlend))
            previous = current
        }
        assertTrue(!controller.isTransitioning, "$name: переход не завершился за $frames кадров")
        assertEquals(0f, controller.pose.rollDeg, "$name: roll обязан быть нулём")
        // Ни один кадр не несёт больше 12% полного хода перехода: рывка нет.
        val totalPosition = positionDelta(before, controller.pose)
        val totalDistance = abs(controller.pose.distance - before.distance)
        val totalBlend = abs(controller.pose.baseBlend - before.baseBlend)
        if (totalPosition > 0.001f) {
            assertTrue(
                maxPosition <= totalPosition * MAX_FRAME_FRACTION,
                "$name: один кадр пронёс ${maxPosition / totalPosition} хода позиции",
            )
        }
        if (totalDistance > 0.001f) {
            assertTrue(
                maxDistance <= totalDistance * MAX_FRAME_FRACTION,
                "$name: один кадр пронёс ${maxDistance / totalDistance} хода дистанции",
            )
        }
        if (totalBlend > 0.001f) {
            assertTrue(
                maxBlend <= totalBlend * MAX_FRAME_FRACTION,
                "$name: один кадр пронёс ${maxBlend / totalBlend} хода baseBlend",
            )
        }
    }

    private fun positionDelta(a: CameraPose, b: CameraPose): Float {
        val d = b.position - a.position
        return kotlin.math.sqrt(d.x * d.x + d.y * d.y + d.z * d.z)
    }

    private fun assertSmooth(name: String, a: CameraPose, b: CameraPose) {
        val positionDelta = (b.position - a.position)
        val positionLen = kotlin.math.sqrt(
            positionDelta.x * positionDelta.x +
                positionDelta.y * positionDelta.y +
                positionDelta.z * positionDelta.z,
        )
        assertTrue(
            positionLen <= MAX_POSITION_STEP,
            "$name: рывок позиции $positionLen > $MAX_POSITION_STEP",
        )
        assertTrue(
            abs(b.distance - a.distance) <= MAX_DISTANCE_STEP,
            "$name: рывок дистанции ${abs(b.distance - a.distance)}",
        )
        assertTrue(
            abs(b.pitchDeg - a.pitchDeg) <= MAX_ANGLE_STEP,
            "$name: рывок наклона ${abs(b.pitchDeg - a.pitchDeg)}",
        )
        assertTrue(
            abs(wrapDeg(b.yawDeg - a.yawDeg)) <= MAX_ANGLE_STEP * 4f,
            "$name: рывок yaw",
        )
        assertTrue(
            abs(b.shiftNdc - a.shiftNdc) <= MAX_SHIFT_STEP,
            "$name: рывок сдвига ${abs(b.shiftNdc - a.shiftNdc)}",
        )
        assertTrue(
            abs(b.baseBlend - a.baseBlend) <= MAX_BLEND_STEP,
            "$name: рывок baseBlend ${abs(b.baseBlend - a.baseBlend)}",
        )
    }

    private fun wrapDeg(value: Float): Float {
        var v = value % 360f
        if (v > 180f) v -= 360f
        if (v < -180f) v += 360f
        return v
    }

    @Test
    fun overviewToBaseIsSmooth() {
        val controller = SystemCameraController(scene)
        runTransition("Overview -> BasePlanet", controller, CameraGoal.BasePlanet("baseA"))
        assertEquals(1f, controller.pose.baseBlend, 0.001f)
        assertEquals(
            SystemCameraController.panelShift(0.34f),
            controller.pose.shiftNdc,
            0.001f,
        )
    }

    @Test
    fun baseToOverviewIsSmooth() {
        val controller = SystemCameraController(scene)
        controller.snapTo(CameraGoal.BasePlanet("baseA"))
        runTransition("BasePlanet -> Overview", controller, CameraGoal.Overview)
        assertEquals(0f, controller.pose.baseBlend, 0.001f)
    }

    @Test
    fun focusFleetToBaseIsSmooth() {
        val controller = SystemCameraController(scene)
        controller.snapTo(CameraGoal.FocusFleet("fleet-1"))
        runTransition("FocusFleet -> BasePlanet", controller, CameraGoal.BasePlanet("baseA"))
    }

    @Test
    fun homeToBaseIsSmooth() {
        val controller = SystemCameraController(scene)
        controller.snapTo(CameraGoal.BasePlanet("home"))
        runTransition("Home -> BasePlanet", controller, CameraGoal.BasePlanet("baseA"))
    }

    @Test
    fun baseAToBaseBIsSmooth() {
        val controller = SystemCameraController(scene)
        controller.snapTo(CameraGoal.BasePlanet("baseA"))
        runTransition("BaseA -> BaseB", controller, CameraGoal.BasePlanet("baseB"))
        assertEquals(1f, controller.pose.baseBlend, 0.001f)
    }

    @Test
    fun baseToSystemToBaseHasNoEmptyFrame() {
        val controller = SystemCameraController(scene)
        controller.snapTo(CameraGoal.BasePlanet("baseA"))
        controller.setGoal(CameraGoal.Overview)
        repeat(8) { controller.step(16L) }
        val midExit = controller.pose
        controller.setGoal(CameraGoal.BasePlanet("baseA"))
        assertEquals(midExit, controller.pose, "смена цели на середине не меняет позу")
        repeat(80) { controller.step(16L) }
        assertTrue(controller.pose.baseBlend > 0.99f, "вход на БАЗУ должен завершиться")
    }

    @Test
    fun extremeVerticalSwipesStayInsideBaseCorridor() {
        val controller = SystemCameraController(scene)
        controller.snapTo(CameraGoal.BasePlanet("baseA"))
        // Экстремальные вертикальные свайпы в обе стороны.
        repeat(200) { i ->
            controller.dragPitch(if (i % 2 == 0) 120f else -140f)
            assertTrue(
                controller.pose.pitchDeg >= -SystemCameraController.BASE_PITCH_LIMIT_DEG - 0.0001f,
                "pitch ниже -22°: ${controller.pose.pitchDeg}",
            )
            assertTrue(
                controller.pose.pitchDeg <= SystemCameraController.BASE_PITCH_LIMIT_DEG + 0.0001f,
                "pitch выше +22°: ${controller.pose.pitchDeg}",
            )
            assertEquals(0f, controller.pose.rollDeg, "roll обязан быть нулём")
        }
        // После выхода в обзор коридор БАЗЫ больше не применяется.
        controller.setGoal(CameraGoal.Overview)
        repeat(80) { controller.step(16L) }
        assertTrue(controller.pose.baseBlend < 0.01f, "выход в обзор должен завершиться")
    }

    @Test
    fun followBuildsPoseFromRendererCommands() {
        val controller = SystemCameraController(scene)
        controller.setAspect(2f)
        controller.follow(
            target = CameraVec(1f, 0.5f, 2f),
            yawDeg = 90f,
            pitchDeg = 20f,
            distance = 5f,
            shiftNdc = 0f,
            baseBlend = 0f,
        )
        val pose = controller.pose
        assertEquals(90f, pose.yawDeg, 0.001f)
        assertEquals(5f, pose.distance, 0.001f)
        assertEquals(1f, pose.target.x, 0.001f)
        assertEquals(0.5f, pose.target.y, 0.001f)
        assertEquals(2f, pose.target.z, 0.001f)
        // yaw = 90°: глаз стоит над осью X на `cos(20°) × 5` от цели.
        assertEquals(1f + kotlin.math.cos(Math.toRadians(20.0)).toFloat() * 5f, pose.position.x, 0.01f)
        assertEquals(0.5f + kotlin.math.sin(Math.toRadians(20.0)).toFloat() * 5f, pose.position.y, 0.01f)
        assertEquals(0f, pose.rollDeg, 0f)
    }

    @Test
    fun followShiftMovesLookPointAside() {
        val controller = SystemCameraController(scene)
        controller.setAspect(16f / 9f)
        controller.follow(
            target = CameraVec.ZERO,
            yawDeg = 0f,
            pitchDeg = 20f,
            distance = 10f,
            shiftNdc = 0.34f,
            baseBlend = 0f,
        )
        assertEquals(0.34f, controller.pose.shiftNdc, 0.001f)
        // Сдвиг под правую панель уводит точку взгляда по +X, глубина не меняется.
        assertTrue(controller.pose.target.x > 1f, "сдвиг не применился: ${controller.pose.target.x}")
        assertEquals(0f, controller.pose.target.z, 0.001f)
    }

    @Test
    fun rendererCommandsDoNotInterruptTransition() {
        val controller = SystemCameraController(scene)
        controller.setGoal(CameraGoal.BasePlanet("baseA"))
        val start = controller.pose
        repeat(5) { controller.step(16L) }
        val mid = controller.pose
        assertTrue(mid != start, "переход не начался")
        controller.follow(
            target = CameraVec(9f, 0f, 9f),
            yawDeg = 123f,
            pitchDeg = 40f,
            distance = 1f,
            shiftNdc = 0f,
            baseBlend = 0f,
        )
        assertEquals(mid, controller.pose, "команды рендерера не прерывают переход")
    }

    @Test
    fun baseGoalUsesRealPlanetCenter() {
        val controller = SystemCameraController(scene)
        controller.snapTo(CameraGoal.BasePlanet("baseB"))
        val center = scene.planetCenter("baseB")
        val pose = controller.pose
        assertEquals(center.y, pose.target.y, 0.001f)
        val dx = pose.target.x - center.x
        val dz = pose.target.z - center.z
        // Боковой сдвиг под панель меньше половины дистанции камеры.
        assertTrue(
            kotlin.math.sqrt(dx * dx + dz * dz) < pose.distance * 0.5f,
            "цель камеры ушла от планеты",
        )
        val ex = pose.position.x - center.x
        val ez = pose.position.z - center.z
        assertTrue(kotlin.math.sqrt(ex * ex + ez * ez) > 0.5f, "камера стоит в центре планеты")
    }

    /**
     * [V43-final] Обзор `СИСТЕМЫ` жёстко закреплён на звезде: свайп не
     * двигает цель, `yaw` и `pitch = 43°` не меняются, `roll = 0`.
     */
    @Test
    fun overviewIsFrozenOnStar() {
        val controller = SystemCameraController(scene)
        controller.setAspect(16f / 9f)
        val start = controller.pose
        assertEquals(SystemCameraController.OVERVIEW_YAW_DEG, start.yawDeg, 0.0001f)
        assertEquals(SystemCameraController.OVERVIEW_PITCH_DEG, start.pitchDeg, 0.0001f)
        repeat(40) { frame ->
            controller.onPan(if (frame % 2 == 0) -18f else 14f, 9f)
            controller.step(16L)
            val current = controller.pose
            assertSmooth("Overview pan #$frame", start, current)
            assertEquals(0f, current.target.x, 0.0001f)
            assertEquals(0f, current.target.z, 0.0001f)
            assertEquals(start.pitchDeg, current.pitchDeg, 0.0001f)
            assertEquals(start.yawDeg, current.yawDeg, 0.0001f)
            assertEquals(0f, current.rollDeg, 0f)
        }
        // Pinch меняет только дистанцию, звезда остаётся в центре.
        controller.onZoom(1.4f)
        repeat(40) { controller.step(16L) }
        assertEquals(0f, controller.pose.target.x, 0.0001f)
        assertEquals(0f, controller.pose.target.z, 0.0001f)
        assertEquals(SystemCameraController.OVERVIEW_YAW_DEG, controller.pose.yawDeg, 0.0001f)
        assertEquals(SystemCameraController.OVERVIEW_PITCH_DEG, controller.pose.pitchDeg, 0.0001f)
    }

    /**
     * [V43] Все переходы без скачка в начале и в конце: первый кадр продолжает
     * `fromPose`, последний — приходит в `toPose`, а следующий шаг его не меняет.
     */
    @Test
    fun transitionsHaveNoEdgeFrameJump() {
        val paths = listOf(
            CameraGoal.Overview to CameraGoal.BasePlanet("baseA"),
            CameraGoal.BasePlanet("baseA") to CameraGoal.Overview,
            CameraGoal.FocusFleet("fleet-1") to CameraGoal.BasePlanet("baseA"),
            CameraGoal.BasePlanet("baseA") to CameraGoal.BasePlanet("baseB"),
        )
        paths.forEach { (from, to) ->
            val controller = SystemCameraController(scene)
            controller.snapTo(from)
            val before = controller.pose
            controller.setGoal(to)
            assertEquals(before, controller.pose, "$from -> $to: setGoal сдвинул готовый кадр")
            controller.step(16L)
            val first = controller.pose
            assertSmooth("$from -> $to: первый кадр", before, first)
            var previous = first
            var guard = 0
            while (controller.isTransitioning && guard++ < 200) {
                controller.step(16L)
                val current = controller.pose
                if (!controller.isTransitioning) {
                    assertSmooth("$from -> $to: последний кадр", previous, current)
                }
                previous = current
            }
            assertTrue(!controller.isTransitioning, "$from -> $to не завершился")
            assertEquals(0f, controller.pose.rollDeg, 0f)
            val settled = controller.pose
            controller.step(16L)
            assertSamePose("$from -> $to: дёрганье после завершения", settled, controller.pose)
        }
    }

    /**
     * [V63f] Фокус на флоте приближает камеру в полёте (`0.75×` от прежней
     * дистанции `0.45×` обзора) и ещё плотнее на орбите цели (`0.60×`).
     */
    @Test
    fun focusFleetZoomsCloserInFlightAndEvenCloserOnOrbit() {
        val controller = SystemCameraController(scene)
        val legacyDistance = scene.overviewDistance() * SystemCameraController.FLEET_FOCUS_BASE_FACTOR

        controller.snapTo(CameraGoal.FocusFleet("fleet-1", phase = FleetFocusPhase.IN_FLIGHT))
        val inFlightDist = controller.pose.distance
        val inFlightRatio = inFlightDist / legacyDistance
        assertTrue(
            inFlightRatio in 0.72f..0.78f,
            "IN_FLIGHT дистанция должна быть 0.72..0.78 от прежней, фактически $inFlightRatio ($inFlightDist)",
        )

        controller.snapTo(CameraGoal.FocusFleet("fleet-1", phase = FleetFocusPhase.ORBIT))
        val orbitDist = controller.pose.distance
        val orbitRatio = orbitDist / legacyDistance
        assertTrue(
            orbitRatio in 0.55f..0.65f,
            "ORBIT дистанция должна быть 0.55..0.65 от прежней, фактически $orbitRatio ($orbitDist)",
        )
        assertTrue(orbitDist < inFlightDist, "ORBIT обязан быть ближе IN_FLIGHT")
        assertTrue(orbitDist >= controller.minDistance, "ORBIT не может пробивать minDistance")
    }

    /**
     * [V63f] В фазе `ORBIT` точка фокуса смещается между флагманом и центром
     * аномалии/цели (`0.50`), а в полёте (`IN_FLIGHT`) остаётся строго на флагмане.
     */
    @Test
    fun focusFleetOrbitBlendsTargetTowardAnomalyCenter() {
        val flagship = scene.fleetPosition("fleet-1")
        val anomalyCenter = CameraVec(6.44f, 0f, -1.56f)

        val inFlightTarget = SystemCameraController.fleetFocusTarget(
            fleetPosition = flagship,
            phase = FleetFocusPhase.IN_FLIGHT,
            objectiveCenter = anomalyCenter,
        )
        assertEquals(flagship.x, inFlightTarget.x, 0.0001f)
        assertEquals(flagship.z, inFlightTarget.z, 0.0001f)

        val orbitTarget = SystemCameraController.fleetFocusTarget(
            fleetPosition = flagship,
            phase = FleetFocusPhase.ORBIT,
            objectiveCenter = anomalyCenter,
        )
        val expectedX = flagship.x + (anomalyCenter.x - flagship.x) * SystemCameraController.FLEET_ORBIT_TARGET_BLEND
        val expectedZ = flagship.z + (anomalyCenter.z - flagship.z) * SystemCameraController.FLEET_ORBIT_TARGET_BLEND
        assertEquals(expectedX, orbitTarget.x, 0.0001f)
        assertEquals(expectedZ, orbitTarget.z, 0.0001f)

        // В CameraGoal.FocusFleet поза на орбите сдвинута к центру аномалии относительно позы без цели.
        val cFlagshipOnly = SystemCameraController(scene)
        cFlagshipOnly.snapTo(CameraGoal.FocusFleet("fleet-1", phase = FleetFocusPhase.ORBIT, targetCenter = null))
        val cBlended = SystemCameraController(scene)
        cBlended.snapTo(CameraGoal.FocusFleet("fleet-1", phase = FleetFocusPhase.ORBIT, targetCenter = anomalyCenter))
        assertEquals(
            (anomalyCenter.x - flagship.x) * SystemCameraController.FLEET_ORBIT_TARGET_BLEND,
            cBlended.pose.target.x - cFlagshipOnly.pose.target.x,
            0.001f,
        )
        assertEquals(
            (anomalyCenter.z - flagship.z) * SystemCameraController.FLEET_ORBIT_TARGET_BLEND,
            cBlended.pose.target.z - cFlagshipOnly.pose.target.z,
            0.001f,
        )
    }

    /**
     * [V63f] Переходы `IN_FLIGHT -> ORBIT -> IN_FLIGHT` плавные без рывков,
     * а ручной зум игрока (`onZoom`) не откатывается контроллером.
     */
    @Test
    fun focusFleetPhaseTransitionsAreSmoothAndRespectManualZoom() {
        val controller = SystemCameraController(scene)
        val anomalyCenter = CameraVec(6.4f, 0f, -1.6f)
        controller.snapTo(CameraGoal.FocusFleet("fleet-1", phase = FleetFocusPhase.IN_FLIGHT))
        runTransition(
            "FocusFleet IN_FLIGHT -> ORBIT",
            controller,
            CameraGoal.FocusFleet("fleet-1", phase = FleetFocusPhase.ORBIT, targetCenter = anomalyCenter),
        )
        assertEquals(
            controller.fleetFocusDistance(FleetFocusPhase.ORBIT),
            controller.pose.distance,
            0.001f,
        )

        // Ручной pinch-зум игрока применяется плавно и удерживается без отката.
        val beforeManual = controller.desiredDistance
        controller.onZoom(1.25f)
        assertTrue(controller.desiredDistance < beforeManual, "ручной зум должен приблизить дистанцию")
        val manualTarget = controller.desiredDistance
        repeat(60) { controller.step(16L) }
        assertEquals(manualTarget, controller.pose.distance, 0.01f)

        // Плавный переход обратно в полёт (`RETURNING`).
        runTransition(
            "FocusFleet ORBIT -> IN_FLIGHT",
            controller,
            CameraGoal.FocusFleet("fleet-1", phase = FleetFocusPhase.IN_FLIGHT),
        )
        assertEquals(
            controller.fleetFocusDistance(FleetFocusPhase.IN_FLIGHT),
            controller.pose.distance,
            0.001f,
        )
    }

    /**
     * [V63i] Фокус и выход на орбитальной внешней планете (`UMBRA REACH`):
     * во время подлёта цель синхронизируется с живыми координатами планеты без
     * пост-переходного рывка, а выход в `Overview` очищает `followTarget` и
     * возвращает камеру строго в `(0, 0, 0)` без отката обратно к планете.
     */
    @Test
    fun orbitingOuterPlanetFocusAndExitHaveNoDesyncOrPullback() {
        var orbitAngleRad = 4.712389f // ~270° (UMBRA REACH)
        val orbitRadius = 5.4f
        val movingScene = object : CameraScene {
            override fun planetCenter(planetId: String): CameraVec =
                if (planetId == "planet_sol_umbra") {
                    CameraVec(
                        kotlin.math.cos(orbitAngleRad.toDouble()).toFloat() * orbitRadius,
                        0f,
                        kotlin.math.sin(orbitAngleRad.toDouble()).toFloat() * orbitRadius,
                    )
                } else {
                    CameraVec.ZERO
                }

            override fun planetRadius(planetId: String): Float = 0.8f
            override fun fleetPosition(fleetId: String): CameraVec? = null
            override fun overviewDistance(): Float = 9.375f
        }

        val controller = SystemCameraController(movingScene)
        controller.setGoal(CameraGoal.BasePlanet("planet_sol_umbra", panelFraction = 0.34f))
        var prev = controller.pose
        var guard = 0
        while (controller.isTransitioning && guard++ < 80) {
            orbitAngleRad += 0.004f
            controller.step(16L)
            assertSmooth("Overview -> UMBRA REACH", prev, controller.pose)
            prev = controller.pose
        }
        assertTrue(!controller.isTransitioning)
        assertTrue(SystemCameraController.pitchInsideBaseCorridor(controller.pose))

        // После подлёта камера должна смотреть точно в текущую (сдвинутую) точку UMBRA REACH.
        val liveCenter = movingScene.planetCenter("planet_sol_umbra")
        val settledPose = controller.pose
        controller.setFollowTarget(liveCenter, rate = 16f, snap = false)
        controller.step(16L)
        assertSamePose("UMBRA REACH post-arrival sync", settledPose, controller.pose)

        // Выход с UMBRA REACH в Overview: старый followTarget не должен тянуть обратно.
        controller.setGoal(CameraGoal.Overview)
        prev = controller.pose
        repeat(40) {
            orbitAngleRad += 0.004f
            controller.step(16L)
            assertSmooth("UMBRA REACH -> Overview", prev, controller.pose)
            prev = controller.pose
        }
        assertTrue(!controller.isTransitioning)
        assertEquals(0f, controller.pose.baseBlend, 0.001f)
        assertEquals(0f, controller.pose.target.x, 0.001f)
        assertEquals(0f, controller.pose.target.z, 0.001f)

        // Дополнительные кадры после выхода не смещают камеру обратно к UMBRA REACH.
        val afterExit = controller.pose
        repeat(10) { controller.step(16L) }
        assertSamePose("Overview after UMBRA REACH exit", afterExit, controller.pose)
    }

    private fun assertSamePose(name: String, a: CameraPose, b: CameraPose) {
        assertEquals(a.distance, b.distance, 0.0005f, "$name: дистанция")
        assertEquals(a.target.x, b.target.x, 0.0005f, "$name: target.x")
        assertEquals(a.target.y, b.target.y, 0.0005f, "$name: target.y")
        assertEquals(a.target.z, b.target.z, 0.0005f, "$name: target.z")
        assertEquals(a.baseBlend, b.baseBlend, 0.0005f, "$name: baseBlend")
        assertEquals(a.pitchDeg, b.pitchDeg, 0.0005f, "$name: питч")
    }

    private companion object {
        // [V42] Абсолютные страховки одного кадра (60 FPS) и доля полного хода.
        const val MAX_POSITION_STEP = 1.1f
        const val MAX_DISTANCE_STEP = 0.45f
        const val MAX_ANGLE_STEP = 1.6f
        const val MAX_SHIFT_STEP = 0.07f
        const val MAX_BLEND_STEP = 0.12f
        const val MAX_FRAME_FRACTION = 0.12f
    }
}
