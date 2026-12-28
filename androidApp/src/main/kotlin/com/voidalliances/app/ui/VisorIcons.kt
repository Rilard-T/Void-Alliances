package com.voidalliances.app.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.voidalliances.core.model.BuildingType
import com.voidalliances.core.model.Faction
import com.voidalliances.core.model.ShipClass
import com.voidalliances.core.model.TroopType

/**
 * Единая библиотека векторных тактических иконок (`ImageVector`, 24x24)
 * для HUD, шторки действий, верфи, казарм, чата и отчётов боя.
 *
 * Все иконки — лёгкий чистый вектор без зависимостей от Material и без
 * создания тяжёлых 3D-вьюшек в списках.
 */
object VisorIcons {

    // --- Эмблемы фракций и пиратов ---

    val FactionAegis: ImageVector by lazy {
        icon("FactionAegis") {
            // Тактический щит с внутренним шевроном.
            path(fill = SolidColor(Color.White), pathFillType = PathFillType.EvenOdd) {
                moveTo(12f, 2f)
                lineTo(20f, 5.5f)
                lineTo(19f, 14f)
                lineTo(12f, 22f)
                lineTo(5f, 14f)
                lineTo(4f, 5.5f)
                close()
                moveTo(12f, 5.2f)
                lineTo(7.4f, 7.3f)
                lineTo(8.1f, 13.1f)
                lineTo(12f, 17.6f)
                lineTo(15.9f, 13.1f)
                lineTo(16.6f, 7.3f)
                close()
            }
            path(fill = SolidColor(Color.White)) {
                moveTo(12f, 8.2f)
                lineTo(14.8f, 12.2f)
                lineTo(12f, 11.1f)
                lineTo(9.2f, 12.2f)
                close()
            }
        }
    }

    val FactionXylar: ImageVector by lazy {
        icon("FactionXylar") {
            // Острый крио-ромб со сдвоенными клинками.
            path(fill = SolidColor(Color.White)) {
                moveTo(12f, 1.8f)
                lineTo(15.4f, 9.2f)
                lineTo(12f, 22.2f)
                lineTo(8.6f, 9.2f)
                close()
            }
            path(fill = SolidColor(Color.White)) {
                moveTo(7.6f, 8.5f)
                lineTo(3.2f, 12f)
                lineTo(7.2f, 15.6f)
                lineTo(6.4f, 12f)
                close()
            }
            path(fill = SolidColor(Color.White)) {
                moveTo(16.4f, 8.5f)
                lineTo(20.8f, 12f)
                lineTo(16.8f, 15.6f)
                lineTo(17.6f, 12f)
                close()
            }
        }
    }

    val FactionVespera: ImageVector by lazy {
        icon("FactionVespera") {
            // Орбитальное крыло и энергетическое ядро.
            path(fill = SolidColor(Color.White)) {
                moveTo(12f, 3f)
                lineTo(21f, 9.5f)
                lineTo(17.5f, 19.5f)
                lineTo(12f, 15.2f)
                lineTo(6.5f, 19.5f)
                lineTo(3f, 9.5f)
                close()
                moveTo(12f, 6.2f)
                lineTo(6.4f, 10.3f)
                lineTo(8.4f, 15.4f)
                lineTo(12f, 12.5f)
                lineTo(15.6f, 15.4f)
                lineTo(17.6f, 10.3f)
                close()
            }
            path(fill = SolidColor(Color.White)) {
                moveTo(12f, 8.6f)
                lineTo(14.1f, 11.4f)
                lineTo(12f, 13.6f)
                lineTo(9.9f, 11.4f)
                close()
            }
        }
    }

    val FactionPirates: ImageVector by lazy {
        icon("FactionPirates") {
            // Стилизованный знак рейдеров: острый череп/прицел.
            path(fill = SolidColor(Color.White), pathFillType = PathFillType.EvenOdd) {
                moveTo(12f, 2.5f)
                lineTo(18.5f, 6.5f)
                lineTo(19f, 13.2f)
                lineTo(15.5f, 16.5f)
                lineTo(15f, 20.5f)
                lineTo(9f, 20.5f)
                lineTo(8.5f, 16.5f)
                lineTo(5f, 13.2f)
                lineTo(5.5f, 6.5f)
                close()
                // Левая глазница
                moveTo(8.2f, 9.4f)
                lineTo(10.8f, 10.4f)
                lineTo(10.2f, 12.4f)
                lineTo(7.8f, 11.6f)
                close()
                // Правая глазница
                moveTo(15.8f, 9.4f)
                lineTo(16.2f, 11.6f)
                lineTo(13.8f, 12.4f)
                lineTo(13.2f, 10.4f)
                close()
            }
            path(fill = SolidColor(Color.White)) {
                moveTo(2.2f, 19.5f)
                lineTo(7.2f, 16.5f)
                lineTo(8.2f, 17.8f)
                lineTo(3.2f, 20.8f)
                close()
                moveTo(21.8f, 19.5f)
                lineTo(20.8f, 20.8f)
                lineTo(15.8f, 17.8f)
                lineTo(16.8f, 16.5f)
                close()
            }
        }
    }

    // --- Силуэты классов кораблей (вид сверху) ---

    val ShipInterceptor: ImageVector by lazy {
        icon("ShipInterceptor") {
            // Узкая стреловидная игла-перехватчик.
            path(fill = SolidColor(Color.White)) {
                moveTo(12f, 2f)
                lineTo(14.3f, 9.5f)
                lineTo(20.5f, 17.5f)
                lineTo(14f, 16.2f)
                lineTo(12f, 21.5f)
                lineTo(10f, 16.2f)
                lineTo(3.5f, 17.5f)
                lineTo(9.7f, 9.5f)
                close()
            }
        }
    }

    val ShipFighter: ImageVector by lazy {
        icon("ShipFighter") {
            // Истребитель со стреловидными крыльями и двумя двигателями.
            path(fill = SolidColor(Color.White)) {
                moveTo(12f, 2.5f)
                lineTo(14.8f, 8.5f)
                lineTo(21.5f, 13.5f)
                lineTo(20.5f, 16.2f)
                lineTo(15.2f, 14.8f)
                lineTo(15.8f, 20.5f)
                lineTo(13.2f, 19f)
                lineTo(12f, 21.2f)
                lineTo(10.8f, 19f)
                lineTo(8.2f, 20.5f)
                lineTo(8.8f, 14.8f)
                lineTo(3.5f, 16.2f)
                lineTo(2.5f, 13.5f)
                lineTo(9.2f, 8.5f)
                close()
            }
        }
    }

    val ShipBomber: ImageVector by lazy {
        icon("ShipBomber") {
            // Тяжёлый широкий корпус с боковыми ракетными гондолами.
            path(fill = SolidColor(Color.White)) {
                moveTo(12f, 3f)
                lineTo(16f, 6.5f)
                lineTo(16.5f, 10f)
                lineTo(21.5f, 11.5f)
                lineTo(21.5f, 17f)
                lineTo(17.5f, 17f)
                lineTo(16.5f, 20.5f)
                lineTo(7.5f, 20.5f)
                lineTo(6.5f, 17f)
                lineTo(2.5f, 17f)
                lineTo(2.5f, 11.5f)
                lineTo(7.5f, 10f)
                lineTo(8f, 6.5f)
                close()
            }
        }
    }

    val ShipCarrier: ImageVector by lazy {
        icon("ShipCarrier") {
            // Массивный флагман-авианосец с двойной палубой.
            path(fill = SolidColor(Color.White), pathFillType = PathFillType.EvenOdd) {
                moveTo(9f, 2f)
                lineTo(15f, 2f)
                lineTo(17.5f, 6f)
                lineTo(19f, 12f)
                lineTo(18f, 21.5f)
                lineTo(14.5f, 21.5f)
                lineTo(13.8f, 18.5f)
                lineTo(10.2f, 18.5f)
                lineTo(9.5f, 21.5f)
                lineTo(6f, 21.5f)
                lineTo(5f, 12f)
                lineTo(6.5f, 6f)
                close()
                // Полётная палуба по центру
                moveTo(10.5f, 6.5f)
                lineTo(13.5f, 6.5f)
                lineTo(13.5f, 15.2f)
                lineTo(10.5f, 15.2f)
                close()
            }
        }
    }

    val ShipCargo: ImageVector by lazy {
        icon("ShipCargo") {
            // Транспортник с модульными грузовыми контейнерами.
            path(fill = SolidColor(Color.White)) {
                moveTo(9.5f, 2.5f)
                lineTo(14.5f, 2.5f)
                lineTo(15.5f, 6f)
                lineTo(8.5f, 6f)
                close()
                moveTo(5.5f, 7.2f)
                lineTo(11.2f, 7.2f)
                lineTo(11.2f, 12.2f)
                lineTo(5.5f, 12.2f)
                close()
                moveTo(12.8f, 7.2f)
                lineTo(18.5f, 7.2f)
                lineTo(18.5f, 12.2f)
                lineTo(12.8f, 12.2f)
                close()
                moveTo(5.5f, 13.4f)
                lineTo(11.2f, 13.4f)
                lineTo(11.2f, 18.4f)
                lineTo(5.5f, 18.4f)
                close()
                moveTo(12.8f, 13.4f)
                lineTo(18.5f, 13.4f)
                lineTo(18.5f, 18.4f)
                lineTo(12.8f, 18.4f)
                close()
                moveTo(8f, 19.4f)
                lineTo(16f, 19.4f)
                lineTo(15f, 21.8f)
                lineTo(9f, 21.8f)
                close()
            }
        }
    }

    // --- Силуэты наземных войск ---

    val TroopInfantry: ImageVector by lazy {
        icon("TroopInfantry") {
            // Штурмовой десантник: шлем + бронежилет.
            path(fill = SolidColor(Color.White)) {
                moveTo(12f, 3f)
                lineTo(15.2f, 4.8f)
                lineTo(15.2f, 8.2f)
                lineTo(12f, 9.6f)
                lineTo(8.8f, 8.2f)
                lineTo(8.8f, 4.8f)
                close()
                moveTo(7.2f, 10.6f)
                lineTo(16.8f, 10.6f)
                lineTo(18.5f, 16f)
                lineTo(15.6f, 16.5f)
                lineTo(15f, 21.5f)
                lineTo(12.6f, 21.5f)
                lineTo(12f, 17f)
                lineTo(11.4f, 21.5f)
                lineTo(9f, 21.5f)
                lineTo(8.4f, 16.5f)
                lineTo(5.5f, 16f)
                close()
            }
        }
    }

    val TroopMech: ImageVector by lazy {
        icon("TroopMech") {
            // Двуногий шагоход-мех.
            path(fill = SolidColor(Color.White)) {
                moveTo(8f, 3.5f)
                lineTo(16f, 3.5f)
                lineTo(18f, 7.5f)
                lineTo(17f, 12.5f)
                lineTo(7f, 12.5f)
                lineTo(6f, 7.5f)
                close()
                moveTo(3f, 6.5f)
                lineTo(5.2f, 6.5f)
                lineTo(5.2f, 13.5f)
                lineTo(3f, 13.5f)
                close()
                moveTo(18.8f, 6.5f)
                lineTo(21f, 6.5f)
                lineTo(21f, 13.5f)
                lineTo(18.8f, 13.5f)
                close()
                moveTo(7.5f, 13.5f)
                lineTo(10.5f, 13.5f)
                lineTo(9.5f, 21.5f)
                lineTo(6.2f, 21.5f)
                close()
                moveTo(13.5f, 13.5f)
                lineTo(16.5f, 13.5f)
                lineTo(17.8f, 21.5f)
                lineTo(14.5f, 21.5f)
                close()
            }
        }
    }

    val TroopSiegeTank: ImageVector by lazy {
        icon("TroopSiegeTank") {
            // Осадный танк с башней и орудием.
            path(fill = SolidColor(Color.White)) {
                moveTo(10.8f, 2f)
                lineTo(13.2f, 2f)
                lineTo(13.2f, 9f)
                lineTo(10.8f, 9f)
                close()
                moveTo(7.5f, 8.5f)
                lineTo(16.5f, 8.5f)
                lineTo(17.5f, 13.5f)
                lineTo(6.5f, 13.5f)
                close()
                moveTo(3.5f, 14.5f)
                lineTo(20.5f, 14.5f)
                lineTo(21.5f, 19.5f)
                lineTo(19.5f, 21.5f)
                lineTo(4.5f, 21.5f)
                lineTo(2.5f, 19.5f)
                close()
            }
        }
    }

    // --- Постройки колонии ---

    val BuildingHq: ImageVector by lazy {
        icon("BuildingHq") {
            path(fill = SolidColor(Color.White)) {
                moveTo(12f, 2f)
                lineTo(15f, 7f)
                lineTo(19.5f, 10f)
                lineTo(19.5f, 21f)
                lineTo(4.5f, 21f)
                lineTo(4.5f, 10f)
                lineTo(9f, 7f)
                close()
            }
        }
    }

    val BuildingMetalMine: ImageVector by lazy {
        icon("BuildingMetalMine") {
            path(fill = SolidColor(Color.White)) {
                moveTo(4f, 20f)
                lineTo(9f, 6f)
                lineTo(15f, 6f)
                lineTo(20f, 20f)
                lineTo(16.5f, 20f)
                lineTo(13.5f, 11f)
                lineTo(10.5f, 11f)
                lineTo(7.5f, 20f)
                close()
                moveTo(10.5f, 13f)
                lineTo(13.5f, 13f)
                lineTo(12f, 21f)
                close()
            }
        }
    }

    val BuildingGasExtractor: ImageVector by lazy {
        icon("BuildingGasExtractor") {
            path(fill = SolidColor(Color.White)) {
                moveTo(12f, 2.5f)
                lineTo(18f, 11.5f)
                lineTo(16.5f, 17.5f)
                lineTo(12f, 20.5f)
                lineTo(7.5f, 17.5f)
                lineTo(6f, 11.5f)
                close()
            }
        }
    }

    val BuildingCrystalSynth: ImageVector by lazy {
        icon("BuildingCrystalSynth") {
            path(fill = SolidColor(Color.White)) {
                moveTo(12f, 2f)
                lineTo(18.5f, 10f)
                lineTo(14.5f, 21.5f)
                lineTo(9.5f, 21.5f)
                lineTo(5.5f, 10f)
                close()
            }
        }
    }

    val BuildingStorage: ImageVector by lazy {
        icon("BuildingStorage") {
            path(fill = SolidColor(Color.White)) {
                moveTo(3.5f, 5f)
                lineTo(20.5f, 5f)
                lineTo(20.5f, 9.5f)
                lineTo(3.5f, 9.5f)
                close()
                moveTo(3.5f, 11f)
                lineTo(11.2f, 11f)
                lineTo(11.2f, 20f)
                lineTo(3.5f, 20f)
                close()
                moveTo(12.8f, 11f)
                lineTo(20.5f, 11f)
                lineTo(20.5f, 20f)
                lineTo(12.8f, 20f)
                close()
            }
        }
    }

    val BuildingShipyard: ImageVector by lazy {
        icon("BuildingShipyard") {
            path(fill = SolidColor(Color.White)) {
                moveTo(3f, 4f)
                lineTo(21f, 4f)
                lineTo(21f, 7f)
                lineTo(18.5f, 7f)
                lineTo(18.5f, 20f)
                lineTo(15.5f, 20f)
                lineTo(15.5f, 7f)
                lineTo(8.5f, 7f)
                lineTo(8.5f, 20f)
                lineTo(5.5f, 20f)
                lineTo(5.5f, 7f)
                lineTo(3f, 7f)
                close()
                moveTo(12f, 9f)
                lineTo(14.2f, 16.5f)
                lineTo(12f, 15.2f)
                lineTo(9.8f, 16.5f)
                close()
            }
        }
    }

    val BuildingBarracks: ImageVector by lazy {
        icon("BuildingBarracks") {
            path(fill = SolidColor(Color.White)) {
                moveTo(4f, 6f)
                lineTo(20f, 6f)
                lineTo(20f, 20f)
                lineTo(4f, 20f)
                close()
                moveTo(6f, 3f)
                lineTo(9f, 3f)
                lineTo(9f, 5.5f)
                lineTo(6f, 5.5f)
                close()
                moveTo(15f, 3f)
                lineTo(18f, 3f)
                lineTo(18f, 5.5f)
                lineTo(15f, 5.5f)
                close()
            }
        }
    }

    val BuildingScanner: ImageVector by lazy {
        icon("BuildingScanner") {
            path(fill = SolidColor(Color.White)) {
                moveTo(12f, 3f)
                lineTo(20f, 11f)
                lineTo(17.8f, 13.2f)
                lineTo(12f, 7.4f)
                lineTo(6.2f, 13.2f)
                lineTo(4f, 11f)
                close()
                moveTo(12f, 10.5f)
                lineTo(16f, 14.5f)
                lineTo(12f, 18.5f)
                lineTo(8f, 14.5f)
                close()
                moveTo(9f, 19.5f)
                lineTo(15f, 19.5f)
                lineTo(16f, 21.5f)
                lineTo(8f, 21.5f)
                close()
            }
        }
    }

    val BuildingTechLab: ImageVector by lazy {
        icon("BuildingTechLab") {
            path(fill = SolidColor(Color.White), pathFillType = PathFillType.EvenOdd) {
                moveTo(12f, 2.5f)
                lineTo(20f, 7.2f)
                lineTo(20f, 16.8f)
                lineTo(12f, 21.5f)
                lineTo(4f, 16.8f)
                lineTo(4f, 7.2f)
                close()
                moveTo(12f, 6.2f)
                lineTo(16.6f, 9f)
                lineTo(16.6f, 15f)
                lineTo(12f, 17.8f)
                lineTo(7.4f, 15f)
                lineTo(7.4f, 9f)
                close()
            }
            path(fill = SolidColor(Color.White)) {
                moveTo(12f, 9.5f)
                lineTo(14.5f, 12f)
                lineTo(12f, 14.5f)
                lineTo(9.5f, 12f)
                close()
            }
        }
    }

    val BuildingTradeHub: ImageVector by lazy {
        icon("BuildingTradeHub") {
            path(fill = SolidColor(Color.White)) {
                moveTo(4f, 8.5f)
                lineTo(15f, 8.5f)
                lineTo(15f, 5.5f)
                lineTo(20.5f, 10f)
                lineTo(15f, 14.5f)
                lineTo(15f, 11.5f)
                lineTo(4f, 11.5f)
                close()
                moveTo(20f, 15.5f)
                lineTo(9f, 15.5f)
                lineTo(9f, 18.5f)
                lineTo(3.5f, 14f)
                lineTo(9f, 9.5f)
                lineTo(9f, 12.5f)
                lineTo(20f, 12.5f)
                close()
            }
        }
    }

    val BuildingOrbitalDefense: ImageVector by lazy {
        icon("BuildingOrbitalDefense") {
            path(fill = SolidColor(Color.White)) {
                moveTo(8.2f, 2.5f)
                lineTo(10.4f, 2.5f)
                lineTo(10.4f, 11f)
                lineTo(8.2f, 11f)
                close()
                moveTo(13.6f, 2.5f)
                lineTo(15.8f, 2.5f)
                lineTo(15.8f, 11f)
                lineTo(13.6f, 11f)
                close()
                moveTo(5.5f, 11.5f)
                lineTo(18.5f, 11.5f)
                lineTo(20f, 18.5f)
                lineTo(16.5f, 21f)
                lineTo(7.5f, 21f)
                lineTo(4f, 18.5f)
                close()
            }
        }
    }

    /**
     * Щит ПВО: вместо круга-прицела этот значок отмечает орбитальную оборону
     * на виде базы и в строке «ORB L1».
     */
    val ShieldDefense: ImageVector by lazy {
        icon("ShieldDefense") {
            path(fill = SolidColor(Color.White), pathFillType = PathFillType.EvenOdd) {
                moveTo(12f, 2.2f)
                lineTo(20.4f, 5.6f)
                lineTo(19.4f, 14.4f)
                lineTo(12f, 21.8f)
                lineTo(4.6f, 14.4f)
                lineTo(3.6f, 5.6f)
                close()
                moveTo(12f, 5.4f)
                lineTo(6.4f, 7.7f)
                lineTo(7.2f, 13.6f)
                lineTo(12f, 18.4f)
                lineTo(16.8f, 13.6f)
                lineTo(17.6f, 7.7f)
                close()
            }
            // Турельный ствол и опорная площадка внутри щита.
            path(fill = SolidColor(Color.White)) {
                moveTo(11.2f, 8.2f)
                lineTo(12.8f, 8.2f)
                lineTo(12.8f, 14.2f)
                lineTo(11.2f, 14.2f)
                close()
                moveTo(8.4f, 14.4f)
                lineTo(15.6f, 14.4f)
                lineTo(15.6f, 16f)
                lineTo(8.4f, 16f)
                close()
            }
        }
    }

    // --- Служебные тактические иконки ---

    val Wrench: ImageVector by lazy {
        icon("Wrench") {
            path(fill = SolidColor(Color.White)) {
                moveTo(19.5f, 7.2f)
                lineTo(16.8f, 9.9f)
                lineTo(14.1f, 7.2f)
                lineTo(16.8f, 4.5f)
                lineTo(14.8f, 3.5f)
                lineTo(11.6f, 6.7f)
                lineTo(11.6f, 10.4f)
                lineTo(4.2f, 17.8f)
                lineTo(6.2f, 19.8f)
                lineTo(13.6f, 12.4f)
                lineTo(17.3f, 12.4f)
                lineTo(20.5f, 9.2f)
                close()
            }
        }
    }

    val AlertDamage: ImageVector by lazy {
        icon("AlertDamage") {
            path(fill = SolidColor(Color.White), pathFillType = PathFillType.EvenOdd) {
                moveTo(12f, 3f)
                lineTo(21.5f, 20f)
                lineTo(2.5f, 20f)
                close()
                moveTo(11f, 9.5f)
                lineTo(13f, 9.5f)
                lineTo(12.7f, 14.5f)
                lineTo(11.3f, 14.5f)
                close()
                moveTo(11f, 16f)
                lineTo(13f, 16f)
                lineTo(13f, 18f)
                lineTo(11f, 18f)
                close()
            }
        }
    }

    val Settings: ImageVector by lazy {
        icon("Settings") {
            // Тактическая шестерня настроек с гексагональным вырезом.
            path(fill = SolidColor(Color.White), pathFillType = PathFillType.EvenOdd) {
                moveTo(10.3f, 2.5f)
                lineTo(13.7f, 2.5f)
                lineTo(14.3f, 5.1f)
                lineTo(16.2f, 5.9f)
                lineTo(18.5f, 4.5f)
                lineTo(20.9f, 6.9f)
                lineTo(19.5f, 9.2f)
                lineTo(20.3f, 11.1f)
                lineTo(22.5f, 11.7f)
                lineTo(22.5f, 14.3f)
                lineTo(20.3f, 14.9f)
                lineTo(19.5f, 16.8f)
                lineTo(20.9f, 19.1f)
                lineTo(18.5f, 21.5f)
                lineTo(16.2f, 20.1f)
                lineTo(14.3f, 20.9f)
                lineTo(13.7f, 23.1f)
                lineTo(10.3f, 23.1f)
                lineTo(9.7f, 20.9f)
                lineTo(7.8f, 20.1f)
                lineTo(5.5f, 21.5f)
                lineTo(3.1f, 19.1f)
                lineTo(4.5f, 16.8f)
                lineTo(3.7f, 14.9f)
                lineTo(1.5f, 14.3f)
                lineTo(1.5f, 11.7f)
                lineTo(3.7f, 11.1f)
                lineTo(4.5f, 9.2f)
                lineTo(3.1f, 6.9f)
                lineTo(5.5f, 4.5f)
                lineTo(7.8f, 5.9f)
                lineTo(9.7f, 5.1f)
                close()
                moveTo(12f, 9.2f)
                lineTo(15.2f, 11.1f)
                lineTo(15.2f, 14.9f)
                lineTo(12f, 16.8f)
                lineTo(8.8f, 14.9f)
                lineTo(8.8f, 11.1f)
                close()
            }
        }
    }

    val WarpGate: ImageVector by lazy {
        icon("WarpGate") {
            // Маяк гиперпрыжка на границе системы: внешнее кольцо и направленный шеврон.
            path(fill = SolidColor(Color.White), pathFillType = PathFillType.EvenOdd) {
                moveTo(12f, 2f)
                lineTo(20.5f, 12f)
                lineTo(12f, 22f)
                lineTo(3.5f, 12f)
                close()
                moveTo(12f, 5.6f)
                lineTo(7.1f, 12f)
                lineTo(12f, 18.4f)
                lineTo(16.9f, 12f)
                close()
            }
            path(fill = SolidColor(Color.White)) {
                moveTo(12f, 8.4f)
                lineTo(15.2f, 12f)
                lineTo(12f, 15.6f)
                lineTo(8.8f, 12f)
                close()
            }
        }
    }

    // --- Навигация: гибридная нижняя полоса ---

    /** Спиральный рукав галактики: ядро и закрученный рукав. */
    val NavGalaxy: ImageVector by lazy {
        icon("NavGalaxy") {
            path(fill = SolidColor(Color.White), pathFillType = PathFillType.EvenOdd) {
                moveTo(12f, 2.8f)
                curveTo(17.1f, 2.8f, 21.2f, 6.9f, 21.2f, 12f)
                curveTo(21.2f, 17.1f, 17.1f, 21.2f, 12f, 21.2f)
                curveTo(7.6f, 21.2f, 4.1f, 18.4f, 3.1f, 14.6f)
                lineTo(5.4f, 13.9f)
                curveTo(6.2f, 16.7f, 8.9f, 18.8f, 12f, 18.8f)
                curveTo(15.8f, 18.8f, 18.8f, 15.8f, 18.8f, 12f)
                curveTo(18.8f, 8.2f, 15.8f, 5.2f, 12f, 5.2f)
                curveTo(10f, 5.2f, 8.2f, 6.1f, 6.9f, 7.5f)
                lineTo(5.2f, 5.9f)
                curveTo(6.9f, 3.9f, 9.3f, 2.8f, 12f, 2.8f)
                close()
            }
            path(fill = SolidColor(Color.White)) {
                moveTo(12f, 9.6f)
                lineTo(14.4f, 12f)
                lineTo(12f, 14.4f)
                lineTo(9.6f, 12f)
                close()
            }
        }
    }

    /** Звезда в центре системы с орбитой. */
    val NavSystem: ImageVector by lazy {
        icon("NavSystem") {
            path(fill = SolidColor(Color.White), pathFillType = PathFillType.EvenOdd) {
                moveTo(12f, 3.6f)
                curveTo(17.6f, 3.6f, 21.8f, 7.2f, 21.8f, 12f)
                curveTo(21.8f, 16.8f, 17.6f, 20.4f, 12f, 20.4f)
                curveTo(6.4f, 20.4f, 2.2f, 16.8f, 2.2f, 12f)
                curveTo(2.2f, 7.2f, 6.4f, 3.6f, 12f, 3.6f)
                close()
                moveTo(12f, 5.4f)
                curveTo(7.4f, 5.4f, 4f, 8.3f, 4f, 12f)
                curveTo(4f, 15.7f, 7.4f, 18.6f, 12f, 18.6f)
                curveTo(16.6f, 18.6f, 20f, 15.7f, 20f, 12f)
                curveTo(20f, 8.3f, 16.6f, 5.4f, 12f, 5.4f)
                close()
            }
            path(fill = SolidColor(Color.White)) {
                moveTo(12f, 6.6f)
                lineTo(13.4f, 10.6f)
                lineTo(17.4f, 12f)
                lineTo(13.4f, 13.4f)
                lineTo(12f, 17.4f)
                lineTo(10.6f, 13.4f)
                lineTo(6.6f, 12f)
                lineTo(10.6f, 10.6f)
                close()
            }
        }
    }

    /** Колония: купол базы над планетой и орбитальная линия. */
    val NavBase: ImageVector by lazy {
        icon("NavBase") {
            path(fill = SolidColor(Color.White)) {
                moveTo(12f, 3.2f)
                lineTo(16.6f, 6.1f)
                lineTo(16.6f, 9.4f)
                lineTo(7.4f, 9.4f)
                lineTo(7.4f, 6.1f)
                close()
            }
            path(fill = SolidColor(Color.White), pathFillType = PathFillType.EvenOdd) {
                moveTo(12f, 9.8f)
                curveTo(16.9f, 9.8f, 20.8f, 13.7f, 20.8f, 18.2f)
                lineTo(3.2f, 18.2f)
                curveTo(3.2f, 13.7f, 7.1f, 9.8f, 12f, 9.8f)
                close()
                moveTo(12f, 12.4f)
                curveTo(8.7f, 12.4f, 6f, 14.7f, 5.4f, 17.2f)
                lineTo(18.6f, 17.2f)
                curveTo(18f, 14.7f, 15.3f, 12.4f, 12f, 12.4f)
                close()
            }
            path(fill = SolidColor(Color.White)) {
                moveTo(2.6f, 19.8f)
                lineTo(21.4f, 19.8f)
                lineTo(21.4f, 21.2f)
                lineTo(2.6f, 21.2f)
                close()
            }
        }
    }

    // --- Сервисные иконки ФЛОТА и ОПЕРАЦИЙ ---

    /** Карандаш: быстрое переименование флагмана. */
    val Edit: ImageVector by lazy {
        icon("Edit") {
            path(fill = SolidColor(Color.White)) {
                moveTo(16.4f, 2.8f)
                lineTo(21.2f, 7.6f)
                lineTo(19f, 9.8f)
                lineTo(14.2f, 5f)
                close()
            }
            path(fill = SolidColor(Color.White)) {
                moveTo(13f, 6.2f)
                lineTo(17.8f, 11f)
                lineTo(7.9f, 20.9f)
                lineTo(3f, 21f)
                lineTo(3.1f, 16.1f)
                close()
            }
        }
    }

    /** Эскорт: малый корабль рядом с носителем. */
    val EscortShip: ImageVector by lazy {
        icon("EscortShip") {
            path(fill = SolidColor(Color.White)) {
                moveTo(12f, 3.4f)
                lineTo(14.4f, 9.4f)
                lineTo(19.4f, 12.4f)
                lineTo(13.8f, 13.6f)
                lineTo(12f, 19.4f)
                lineTo(10.2f, 13.6f)
                lineTo(4.6f, 12.4f)
                lineTo(9.6f, 9.4f)
                close()
            }
        }
    }

    /** Десант: шлем высадки. */
    val Helmet: ImageVector by lazy {
        icon("Helmet") {
            path(fill = SolidColor(Color.White), pathFillType = PathFillType.EvenOdd) {
                moveTo(12f, 3.2f)
                curveTo(16.2f, 3.2f, 19.2f, 6.4f, 19.2f, 10.6f)
                lineTo(19.2f, 14.2f)
                lineTo(4.8f, 14.2f)
                lineTo(4.8f, 10.6f)
                curveTo(4.8f, 6.4f, 7.8f, 3.2f, 12f, 3.2f)
                close()
                moveTo(9.4f, 8.2f)
                lineTo(14.6f, 8.2f)
                lineTo(14.6f, 12.2f)
                lineTo(9.4f, 12.2f)
                close()
            }
            path(fill = SolidColor(Color.White)) {
                moveTo(4.8f, 15.6f)
                lineTo(19.2f, 15.6f)
                lineTo(19.2f, 17.4f)
                lineTo(4.8f, 17.4f)
                close()
                moveTo(6.6f, 18.8f)
                lineTo(17.4f, 18.8f)
                lineTo(16.6f, 20.6f)
                lineTo(7.4f, 20.6f)
                close()
            }
        }
    }

    /** Транспорт: грузовой контейнер. */
    val CargoContainer: ImageVector by lazy {
        icon("CargoContainer") {
            path(fill = SolidColor(Color.White), pathFillType = PathFillType.EvenOdd) {
                moveTo(3.4f, 5.4f)
                lineTo(20.6f, 5.4f)
                lineTo(20.6f, 20.6f)
                lineTo(3.4f, 20.6f)
                close()
                moveTo(5.4f, 7.4f)
                lineTo(18.6f, 7.4f)
                lineTo(18.6f, 18.6f)
                lineTo(5.4f, 18.6f)
                close()
            }
            path(fill = SolidColor(Color.White)) {
                moveTo(9.2f, 7.4f)
                lineTo(10.8f, 7.4f)
                lineTo(10.8f, 18.6f)
                lineTo(9.2f, 18.6f)
                close()
                moveTo(13.2f, 7.4f)
                lineTo(14.8f, 7.4f)
                lineTo(14.8f, 18.6f)
                lineTo(13.2f, 18.6f)
                close()
            }
        }
    }

    /** Разведка: радар с сектором сканирования. */
    val Radar: ImageVector by lazy {
        icon("Radar") {
            path(fill = SolidColor(Color.White), pathFillType = PathFillType.EvenOdd) {
                moveTo(12f, 3.2f)
                curveTo(16.9f, 3.2f, 20.8f, 7.1f, 20.8f, 12f)
                curveTo(20.8f, 16.9f, 16.9f, 20.8f, 12f, 20.8f)
                curveTo(7.1f, 20.8f, 3.2f, 16.9f, 3.2f, 12f)
                curveTo(3.2f, 7.1f, 7.1f, 3.2f, 12f, 3.2f)
                close()
                moveTo(12f, 5f)
                curveTo(8.1f, 5f, 5f, 8.1f, 5f, 12f)
                curveTo(5f, 15.9f, 8.1f, 19f, 12f, 19f)
                curveTo(15.9f, 19f, 19f, 15.9f, 19f, 12f)
                curveTo(19f, 8.1f, 15.9f, 5f, 12f, 5f)
                close()
            }
            path(fill = SolidColor(Color.White)) {
                // Луч сканирования и ядро радара.
                moveTo(11.3f, 12.7f)
                lineTo(19.6f, 6.4f)
                lineTo(20.4f, 7.6f)
                lineTo(12.7f, 13.4f)
                close()
                moveTo(10.9f, 10.9f)
                lineTo(13.1f, 10.9f)
                lineTo(13.1f, 13.1f)
                lineTo(10.9f, 13.1f)
                close()
            }
        }
    }

    /** Аккордеон раскрыт: тонкая стрелка вверх. */
    val ChevronUp: ImageVector by lazy {
        icon("ChevronUp") {
            path(fill = SolidColor(Color.White)) {
                moveTo(12f, 7.2f)
                lineTo(19f, 14.4f)
                lineTo(17.4f, 16f)
                lineTo(12f, 10.5f)
                lineTo(6.6f, 16f)
                lineTo(5f, 14.4f)
                close()
            }
        }
    }

    /** Аккордеон свёрнут: тонкая стрелка вниз. */
    val ChevronDown: ImageVector by lazy {
        icon("ChevronDown") {
            path(fill = SolidColor(Color.White)) {
                moveTo(12f, 16.8f)
                lineTo(5f, 9.6f)
                lineTo(6.6f, 8f)
                lineTo(12f, 13.5f)
                lineTo(17.4f, 8f)
                lineTo(19f, 9.6f)
                close()
            }
        }
    }

    /** Штурм: прицел. */
    val Crosshair: ImageVector by lazy {
        icon("Crosshair") {
            path(fill = SolidColor(Color.White), pathFillType = PathFillType.EvenOdd) {
                moveTo(12f, 2.6f)
                curveTo(17.2f, 2.6f, 21.4f, 6.8f, 21.4f, 12f)
                curveTo(21.4f, 17.2f, 17.2f, 21.4f, 12f, 21.4f)
                curveTo(6.8f, 21.4f, 2.6f, 17.2f, 2.6f, 12f)
                curveTo(2.6f, 6.8f, 6.8f, 2.6f, 12f, 2.6f)
                close()
                moveTo(12f, 4.4f)
                curveTo(7.8f, 4.4f, 4.4f, 7.8f, 4.4f, 12f)
                curveTo(4.4f, 16.2f, 7.8f, 19.6f, 12f, 19.6f)
                curveTo(16.2f, 19.6f, 19.6f, 16.2f, 19.6f, 12f)
                curveTo(19.6f, 7.8f, 16.2f, 4.4f, 12f, 4.4f)
                close()
            }
            path(fill = SolidColor(Color.White)) {
                moveTo(11.2f, 1f)
                lineTo(12.8f, 1f)
                lineTo(12.8f, 6.4f)
                lineTo(11.2f, 6.4f)
                close()
                moveTo(11.2f, 17.6f)
                lineTo(12.8f, 17.6f)
                lineTo(12.8f, 23f)
                lineTo(11.2f, 23f)
                close()
                moveTo(1f, 11.2f)
                lineTo(6.4f, 11.2f)
                lineTo(6.4f, 12.8f)
                lineTo(1f, 12.8f)
                close()
                moveTo(17.6f, 11.2f)
                lineTo(23f, 11.2f)
                lineTo(23f, 12.8f)
                lineTo(17.6f, 12.8f)
                close()
            }
        }
    }

    // --- Разделы верхнего HUD (силуэты по сетке 24x24) ---

    /** Флот: силуэт носителя с полётной палубой и островком рубки. */
    val HudFleet: ImageVector by lazy {
        icon("HudFleet") {
            path(fill = SolidColor(Color.White), pathFillType = PathFillType.EvenOdd) {
                moveTo(2.6f, 12f)
                lineTo(7.4f, 7.4f)
                lineTo(16.6f, 7.4f)
                lineTo(21.4f, 12f)
                lineTo(16.6f, 16.6f)
                lineTo(7.4f, 16.6f)
                close()
                moveTo(4.4f, 12f)
                lineTo(7.6f, 8.9f)
                lineTo(16.4f, 8.9f)
                lineTo(19.6f, 12f)
                lineTo(16.4f, 15.1f)
                lineTo(7.6f, 15.1f)
                close()
            }
            path(fill = SolidColor(Color.White)) {
                moveTo(10.4f, 10.6f)
                lineTo(13.6f, 10.6f)
                lineTo(13.6f, 13.4f)
                lineTo(10.4f, 13.4f)
                close()
                moveTo(5.6f, 11.3f)
                lineTo(8.4f, 11.3f)
                lineTo(8.4f, 12.7f)
                lineTo(5.6f, 12.7f)
                close()
                moveTo(15.6f, 11.3f)
                lineTo(18.4f, 11.3f)
                lineTo(18.4f, 12.7f)
                lineTo(15.6f, 12.7f)
                close()
            }
        }
    }

    /** Контракты: планшет связного с печатью брокера. */
    val HudContracts: ImageVector by lazy {
        icon("HudContracts") {
            path(fill = SolidColor(Color.White), pathFillType = PathFillType.EvenOdd) {
                moveTo(4.2f, 2.6f)
                lineTo(19.8f, 2.6f)
                lineTo(19.8f, 21.4f)
                lineTo(4.2f, 21.4f)
                close()
                moveTo(6.0f, 4.4f)
                lineTo(6.0f, 19.6f)
                lineTo(18.0f, 19.6f)
                lineTo(18.0f, 4.4f)
                close()
            }
            path(fill = SolidColor(Color.White)) {
                moveTo(7.6f, 7.0f)
                lineTo(16.4f, 7.0f)
                lineTo(16.4f, 8.2f)
                lineTo(7.6f, 8.2f)
                close()
                moveTo(7.6f, 10.2f)
                lineTo(14.4f, 10.2f)
                lineTo(14.4f, 11.4f)
                lineTo(7.6f, 11.4f)
                close()
            }
            path(fill = SolidColor(Color.White), pathFillType = PathFillType.EvenOdd) {
                moveTo(16.6f, 13.2f)
                curveTo(18.6f, 13.2f, 20.2f, 14.8f, 20.2f, 16.8f)
                curveTo(20.2f, 18.8f, 18.6f, 20.4f, 16.6f, 20.4f)
                curveTo(14.6f, 20.4f, 13.0f, 18.8f, 13.0f, 16.8f)
                curveTo(13.0f, 14.8f, 14.6f, 13.2f, 16.6f, 13.2f)
                close()
                moveTo(16.6f, 14.9f)
                curveTo(15.5f, 14.9f, 14.7f, 15.7f, 14.7f, 16.8f)
                curveTo(14.7f, 17.9f, 15.5f, 18.7f, 16.6f, 18.7f)
                curveTo(17.7f, 18.7f, 18.5f, 17.9f, 18.5f, 16.8f)
                curveTo(18.5f, 15.7f, 17.7f, 14.9f, 16.6f, 14.9f)
                close()
            }
        }
    }

    /** Технологии: атом с ядром и диагональной орбитой. */
    val HudTech: ImageVector by lazy {
        icon("HudTech") {
            path(fill = SolidColor(Color.White), pathFillType = PathFillType.EvenOdd) {
                moveTo(2.8f, 8.4f)
                lineTo(8.4f, 2.8f)
                lineTo(21.2f, 15.6f)
                lineTo(15.6f, 21.2f)
                close()
                moveTo(8.4f, 5.6f)
                lineTo(5.6f, 8.4f)
                lineTo(15.6f, 18.4f)
                lineTo(18.4f, 15.6f)
                close()
            }
            path(fill = SolidColor(Color.White)) {
                moveTo(12f, 8.6f)
                curveTo(13.9f, 8.6f, 15.4f, 10.1f, 15.4f, 12f)
                curveTo(15.4f, 13.9f, 13.9f, 15.4f, 12f, 15.4f)
                curveTo(10.1f, 15.4f, 8.6f, 13.9f, 8.6f, 12f)
                curveTo(8.6f, 10.1f, 10.1f, 8.6f, 12f, 8.6f)
                close()
            }
        }
    }

    /** Журнал: планшет событий с зажимом. */
    val HudJournal: ImageVector by lazy {
        icon("HudJournal") {
            path(fill = SolidColor(Color.White), pathFillType = PathFillType.EvenOdd) {
                moveTo(5.0f, 3.4f)
                lineTo(19.0f, 3.4f)
                lineTo(19.0f, 21.4f)
                lineTo(5.0f, 21.4f)
                close()
                moveTo(6.8f, 5.2f)
                lineTo(6.8f, 19.6f)
                lineTo(17.2f, 19.6f)
                lineTo(17.2f, 5.2f)
                close()
            }
            path(fill = SolidColor(Color.White)) {
                moveTo(9.2f, 1.6f)
                lineTo(14.8f, 1.6f)
                lineTo(14.8f, 4.8f)
                lineTo(9.2f, 4.8f)
                close()
                moveTo(8.2f, 7.6f)
                lineTo(15.8f, 7.6f)
                lineTo(15.8f, 8.8f)
                lineTo(8.2f, 8.8f)
                close()
                moveTo(8.2f, 10.9f)
                lineTo(15.8f, 10.9f)
                lineTo(15.8f, 12.1f)
                lineTo(8.2f, 12.1f)
                close()
                moveTo(8.2f, 14.2f)
                lineTo(13.4f, 14.2f)
                lineTo(13.4f, 15.4f)
                lineTo(8.2f, 15.4f)
                close()
            }
        }
    }

    /** Альянс: два сцепленных кольца пакта. */
    val HudAlliance: ImageVector by lazy {
        icon("HudAlliance") {
            path(fill = SolidColor(Color.White), pathFillType = PathFillType.EvenOdd) {
                moveTo(8.8f, 5.6f)
                curveTo(12.3f, 5.6f, 15.2f, 8.5f, 15.2f, 12f)
                curveTo(15.2f, 15.5f, 12.3f, 18.4f, 8.8f, 18.4f)
                curveTo(5.3f, 18.4f, 2.4f, 15.5f, 2.4f, 12f)
                curveTo(2.4f, 8.5f, 5.3f, 5.6f, 8.8f, 5.6f)
                close()
                moveTo(8.8f, 7.5f)
                curveTo(6.3f, 7.5f, 4.3f, 9.5f, 4.3f, 12f)
                curveTo(4.3f, 14.5f, 6.3f, 16.5f, 8.8f, 16.5f)
                curveTo(11.3f, 16.5f, 13.3f, 14.5f, 13.3f, 12f)
                curveTo(13.3f, 9.5f, 11.3f, 7.5f, 8.8f, 7.5f)
                close()
            }
            path(fill = SolidColor(Color.White), pathFillType = PathFillType.EvenOdd) {
                moveTo(15.2f, 5.6f)
                curveTo(18.7f, 5.6f, 21.6f, 8.5f, 21.6f, 12f)
                curveTo(21.6f, 15.5f, 18.7f, 18.4f, 15.2f, 18.4f)
                curveTo(11.7f, 18.4f, 8.8f, 15.5f, 8.8f, 12f)
                curveTo(8.8f, 8.5f, 11.7f, 5.6f, 15.2f, 5.6f)
                close()
                moveTo(15.2f, 7.5f)
                curveTo(12.7f, 7.5f, 10.7f, 9.5f, 10.7f, 12f)
                curveTo(10.7f, 14.5f, 12.7f, 16.5f, 15.2f, 16.5f)
                curveTo(17.7f, 16.5f, 19.7f, 14.5f, 19.7f, 12f)
                curveTo(19.7f, 9.5f, 17.7f, 7.5f, 15.2f, 7.5f)
                close()
            }
        }
    }

    /** Скорость симуляции: двойной шеврон вперёд. */
    val HudSpeed: ImageVector by lazy {
        icon("HudSpeed") {
            path(fill = SolidColor(Color.White)) {
                moveTo(2.6f, 4.6f)
                lineTo(10.2f, 12f)
                lineTo(2.6f, 19.4f)
                lineTo(5.2f, 19.4f)
                lineTo(12.8f, 12f)
                lineTo(5.2f, 4.6f)
                close()
                moveTo(11.4f, 4.6f)
                lineTo(19.0f, 12f)
                lineTo(11.4f, 19.4f)
                lineTo(14.0f, 19.4f)
                lineTo(21.6f, 12f)
                lineTo(14.0f, 4.6f)
                close()
            }
        }
    }

    /**
     * [UX-01] Реестр слотов колонии: контурный гаечный ключ (24x24, обводка 1.6).
     * Открытая головка ключа читается на 15dp так же ясно, как иконки зданий.
     */
    val HudBaseSlots: ImageVector by lazy {
        icon("HudBaseSlots") {
            strokePath {
                // Открытый зев головки ключа.
                moveTo(13.83f, 3.48f)
                lineTo(14.27f, 5.12f)
                arcTo(3.6f, 3.6f, 0f, true, true, 11.72f, 7.67f)
                lineTo(10.08f, 7.23f)
            }
            strokePath {
                // Ручка ключа.
                moveTo(12.98f, 12.58f)
                lineTo(5.38f, 20.18f)
                lineTo(3.82f, 18.62f)
                lineTo(11.42f, 11.02f)
            }
        }
    }

    /**
     * [UX-02] Сводка колоний «Империя»: центральная планета с орбитальной дугой
     * и тремя узлами короны сверху (24x24, обводка 1.6).
     */
    val HudEmpire: ImageVector by lazy {
        icon("HudEmpire") {
            strokePath {
                // Центральная планета.
                moveTo(16.2f, 14f)
                arcTo(4.2f, 4.2f, 0f, true, true, 7.8f, 14f)
                arcTo(4.2f, 4.2f, 0f, true, true, 16.2f, 14f)
            }
            strokePath {
                // Нижняя орбитальная дуга.
                moveTo(4.5f, 16.4f)
                curveTo(7.2f, 19.6f, 16.8f, 19.6f, 19.5f, 16.4f)
            }
            strokePath {
                // Тактическая корона колоний сверху.
                moveTo(5.6f, 8.2f)
                lineTo(8.8f, 5.4f)
                lineTo(12f, 7.4f)
                lineTo(15.2f, 5.4f)
                lineTo(18.4f, 8.2f)
            }
        }
    }

    /** Косметика: планета с образцом цвета. */
    val HudCosmetics: ImageVector by lazy {
        icon("HudCosmetics") {
            path(fill = SolidColor(Color.White), pathFillType = PathFillType.EvenOdd) {
                moveTo(11f, 2.6f)
                curveTo(15.6f, 2.6f, 19.4f, 6.4f, 19.4f, 11f)
                curveTo(19.4f, 15.6f, 15.6f, 19.4f, 11f, 19.4f)
                curveTo(6.4f, 19.4f, 2.6f, 15.6f, 2.6f, 11f)
                curveTo(2.6f, 6.4f, 6.4f, 2.6f, 11f, 2.6f)
                close()
                moveTo(11f, 4.6f)
                curveTo(7.5f, 4.6f, 4.6f, 7.5f, 4.6f, 11f)
                curveTo(4.6f, 14.5f, 7.5f, 17.4f, 11f, 17.4f)
                curveTo(14.5f, 17.4f, 17.4f, 14.5f, 17.4f, 11f)
                curveTo(17.4f, 7.5f, 14.5f, 4.6f, 11f, 4.6f)
                close()
            }
            path(fill = SolidColor(Color.White)) {
                moveTo(18.2f, 14.4f)
                curveTo(19.9f, 14.4f, 21.3f, 15.8f, 21.3f, 17.5f)
                curveTo(21.3f, 19.2f, 19.9f, 20.6f, 18.2f, 20.6f)
                curveTo(16.5f, 20.6f, 15.1f, 19.2f, 15.1f, 17.5f)
                curveTo(15.1f, 15.8f, 16.5f, 14.4f, 18.2f, 14.4f)
                close()
            }
        }
    }

    // --- [QA-08] Ресурсы в полосе верхнего HUD: слиток, баллон, кристалл, ромб ---

    /** `MTL`: металлический слиток со скошенными гранями. */
    val ResourceMetal: ImageVector by lazy {
        icon("ResourceMetal") {
            path(fill = SolidColor(Color.White), pathFillType = PathFillType.EvenOdd) {
                moveTo(4.4f, 8.6f)
                lineTo(19.6f, 8.6f)
                lineTo(21.4f, 12.4f)
                lineTo(21.4f, 17.2f)
                lineTo(2.6f, 17.2f)
                lineTo(2.6f, 12.4f)
                close()
                moveTo(6.6f, 10.4f)
                lineTo(17.4f, 10.4f)
                lineTo(18.6f, 12.9f)
                lineTo(18.6f, 15.4f)
                lineTo(5.4f, 15.4f)
                lineTo(5.4f, 12.9f)
                close()
            }
        }
    }

    /** `GAS`: газовый баллон с вентилем. */
    val ResourceGas: ImageVector by lazy {
        icon("ResourceGas") {
            path(fill = SolidColor(Color.White), pathFillType = PathFillType.EvenOdd) {
                moveTo(10.4f, 3.2f)
                lineTo(13.6f, 3.2f)
                lineTo(13.6f, 5.4f)
                lineTo(16.2f, 8.4f)
                lineTo(16.2f, 18.4f)
                lineTo(14.2f, 20.8f)
                lineTo(9.8f, 20.8f)
                lineTo(7.8f, 18.4f)
                lineTo(7.8f, 8.4f)
                lineTo(10.4f, 5.4f)
                close()
                moveTo(9.8f, 9.4f)
                lineTo(9.8f, 17.9f)
                lineTo(11.0f, 19.0f)
                lineTo(13.0f, 19.0f)
                lineTo(14.2f, 17.9f)
                lineTo(14.2f, 9.4f)
                close()
            }
        }
    }

    /** `CRY`: огранённый кристалл. */
    val ResourceCrystal: ImageVector by lazy {
        icon("ResourceCrystal") {
            path(fill = SolidColor(Color.White), pathFillType = PathFillType.EvenOdd) {
                moveTo(12f, 2.4f)
                lineTo(16.4f, 7.4f)
                lineTo(18.6f, 13.6f)
                lineTo(12f, 21.6f)
                lineTo(5.4f, 13.6f)
                lineTo(7.6f, 7.4f)
                close()
                moveTo(12f, 5.6f)
                lineTo(9.6f, 8.6f)
                lineTo(8.2f, 12.9f)
                lineTo(12f, 18.2f)
                lineTo(15.8f, 12.9f)
                lineTo(14.4f, 8.6f)
                close()
            }
        }
    }

    /** `VC`: ромб войд-ядер с внутренним огранённым ядром. */
    val ResourceVoidCores: ImageVector by lazy {
        icon("ResourceVoidCores") {
            path(fill = SolidColor(Color.White), pathFillType = PathFillType.EvenOdd) {
                moveTo(12f, 2.2f)
                lineTo(21.4f, 12f)
                lineTo(12f, 21.8f)
                lineTo(2.6f, 12f)
                close()
                moveTo(12f, 5.8f)
                lineTo(6.2f, 12f)
                lineTo(12f, 18.2f)
                lineTo(17.8f, 12f)
                close()
            }
            path(fill = SolidColor(Color.White)) {
                moveTo(12f, 9.2f)
                lineTo(14.6f, 12f)
                lineTo(12f, 14.8f)
                lineTo(9.4f, 12f)
                close()
            }
        }
    }

    // --- [QA-10] Статы кораблей иконками: корпус / урон / скорость ---

    /** `HP`: корпус-щит. */
    val StatHull: ImageVector by lazy {
        icon("StatHull") {
            path(fill = SolidColor(Color.White), pathFillType = PathFillType.EvenOdd) {
                moveTo(12f, 2.2f)
                lineTo(20.4f, 5.4f)
                lineTo(20.4f, 12.2f)
                lineTo(12f, 21.8f)
                lineTo(3.6f, 12.2f)
                lineTo(3.6f, 5.4f)
                close()
                moveTo(12f, 5.4f)
                lineTo(6.0f, 7.6f)
                lineTo(6.0f, 11.4f)
                lineTo(12f, 18.0f)
                lineTo(18.0f, 11.4f)
                lineTo(18.0f, 7.6f)
                close()
            }
        }
    }

    /** `DMG`: звездообразный удар. */
    val StatDamage: ImageVector by lazy {
        icon("StatDamage") {
            path(fill = SolidColor(Color.White)) {
                moveTo(12f, 2f)
                lineTo(14.2f, 8.2f)
                lineTo(20.6f, 5.8f)
                lineTo(16.4f, 11.4f)
                lineTo(22f, 15f)
                lineTo(15f, 15.4f)
                lineTo(16.6f, 22f)
                lineTo(12f, 17.2f)
                lineTo(7.4f, 22f)
                lineTo(9f, 15.4f)
                lineTo(2f, 15f)
                lineTo(7.6f, 11.4f)
                lineTo(3.4f, 5.8f)
                lineTo(9.8f, 8.2f)
                close()
            }
        }
    }

    /** `SPD`: двойной шеврон скорости. */
    val StatSpeed: ImageVector by lazy {
        icon("StatSpeed") {
            path(fill = SolidColor(Color.White)) {
                moveTo(2.6f, 3.8f)
                lineTo(12f, 10.4f)
                lineTo(21.4f, 3.8f)
                lineTo(21.4f, 8.2f)
                lineTo(12f, 14.8f)
                lineTo(2.6f, 8.2f)
                close()
                moveTo(2.6f, 10.4f)
                lineTo(12f, 17f)
                lineTo(21.4f, 10.4f)
                lineTo(21.4f, 14.8f)
                lineTo(12f, 21.4f)
                lineTo(2.6f, 14.8f)
                close()
            }
        }
    }

    /** Реплей: пуск. */
    val ReplayPlay: ImageVector by lazy {
        icon("ReplayPlay") {
            path(fill = SolidColor(Color.White)) {
                moveTo(6.6f, 3.6f)
                lineTo(20.4f, 12f)
                lineTo(6.6f, 20.4f)
                close()
            }
        }
    }

    /** Реплей: пауза. */
    val ReplayPause: ImageVector by lazy {
        icon("ReplayPause") {
            path(fill = SolidColor(Color.White)) {
                moveTo(6.6f, 3.8f)
                lineTo(10.4f, 3.8f)
                lineTo(10.4f, 20.2f)
                lineTo(6.6f, 20.2f)
                close()
                moveTo(13.6f, 3.8f)
                lineTo(17.4f, 3.8f)
                lineTo(17.4f, 20.2f)
                lineTo(13.6f, 20.2f)
                close()
            }
        }
    }

    fun factionEmblem(faction: Faction): ImageVector = when (faction) {
        Faction.AEGIS -> FactionAegis
        Faction.XYLAR -> FactionXylar
        Faction.VESPERA -> FactionVespera
        Faction.PIRATES -> FactionPirates
    }

    fun shipSilhouette(shipClass: ShipClass): ImageVector = when (shipClass) {
        ShipClass.INTERCEPTOR -> ShipInterceptor
        ShipClass.FIGHTER -> ShipFighter
        ShipClass.BOMBER -> ShipBomber
        ShipClass.CARRIER -> ShipCarrier
        ShipClass.CARGO -> ShipCargo
    }

    fun troopIcon(troopType: TroopType): ImageVector = when (troopType) {
        TroopType.INFANTRY -> TroopInfantry
        TroopType.MECH -> TroopMech
        TroopType.SIEGE_TANK -> TroopSiegeTank
    }

    fun buildingIcon(type: BuildingType): ImageVector = when (type) {
        BuildingType.HQ -> BuildingHq
        BuildingType.METAL_MINE -> BuildingMetalMine
        BuildingType.GAS_EXTRACTOR -> BuildingGasExtractor
        BuildingType.CRYSTAL_SYNTHESIZER -> BuildingCrystalSynth
        BuildingType.STORAGE -> BuildingStorage
        BuildingType.SHIPYARD -> BuildingShipyard
        BuildingType.BARRACKS -> BuildingBarracks
        BuildingType.SCANNER -> BuildingScanner
        BuildingType.TECH_LAB -> BuildingTechLab
        BuildingType.TRADE_HUB -> BuildingTradeHub
        BuildingType.ORBITAL_DEFENSE -> BuildingOrbitalDefense
    }

    /**
     * [V62d-4] Сканер, Лаборатория и Торговый пост получают собственные
     * векторные иконки вместо общего PNG `ic_bldg_lab` (колба).
     */
    fun buildingVectorIconOrNull(type: BuildingType): ImageVector? = when (type) {
        BuildingType.SCANNER -> BuildingScanner
        BuildingType.TECH_LAB -> BuildingTechLab
        BuildingType.TRADE_HUB -> BuildingTradeHub
        else -> null
    }

    // --- Навигация по карте галактики ---

    /** Дом: возврат к домашней системе и своим колониям. */
    val Home: ImageVector by lazy {
        icon("Home") {
            strokePath {
                moveTo(3.5f, 11f)
                lineTo(12f, 3.5f)
                lineTo(20.5f, 11f)
                moveTo(6f, 10.5f)
                lineTo(6f, 20f)
                lineTo(18f, 20f)
                lineTo(18f, 10.5f)
                moveTo(10f, 20f)
                lineTo(10f, 14f)
                lineTo(14f, 14f)
                lineTo(14f, 20f)
            }
        }
    }

    /** Поиск систем и координат. */
    val Search: ImageVector by lazy {
        icon("Search") {
            strokePath {
                moveTo(16.4f, 10.6f)
                arcTo(6.2f, 6.2f, 0f, true, true, 16.3f, 10.7f)
                moveTo(15.2f, 15.2f)
                lineTo(20.5f, 20.5f)
            }
        }
    }

    /** Закладка/избранная система. */
    val Star: ImageVector by lazy {
        icon("Star") {
            path(fill = SolidColor(Color.White)) {
                moveTo(12f, 2.6f)
                lineTo(14.9f, 9.1f)
                lineTo(21.4f, 9.9f)
                lineTo(16.6f, 14.2f)
                lineTo(18f, 20.6f)
                lineTo(12f, 17.1f)
                lineTo(6f, 20.6f)
                lineTo(7.4f, 14.2f)
                lineTo(2.6f, 9.9f)
                lineTo(9.1f, 9.1f)
                close()
            }
        }
    }

    // --- [V64g-fix] Верхние правые инструментальные глифы Visor HUD (24×24, единый визуальный вес) ---

    /** Контракты: точёный тактический планшет с верхним зажимом и тремя чистыми прорезями задач. */
    val TopContracts: ImageVector by lazy {
        icon("TopContracts") {
            path(fill = SolidColor(Color.White), pathFillType = PathFillType.EvenOdd) {
                // Корпус планшета с аккуратной нишей под верхний зажим.
                moveTo(6.8f, 4.6f)
                lineTo(8.5f, 4.6f)
                lineTo(8.5f, 6.6f)
                lineTo(15.5f, 6.6f)
                lineTo(15.5f, 4.6f)
                lineTo(17.2f, 4.6f)
                curveTo(18.4f, 4.6f, 19.2f, 5.4f, 19.2f, 6.6f)
                lineTo(19.2f, 19.2f)
                curveTo(19.2f, 20.4f, 18.4f, 21.2f, 17.2f, 21.2f)
                lineTo(6.8f, 21.2f)
                curveTo(5.6f, 21.2f, 4.8f, 20.4f, 4.8f, 19.2f)
                lineTo(4.8f, 6.6f)
                curveTo(4.8f, 5.4f, 5.6f, 4.6f, 6.8f, 4.6f)
                close()
                // Три чистые горизонтальные прорези строк (3-я короче, как на концепте).
                moveTo(7.4f, 9.5f)
                lineTo(16.6f, 9.5f)
                lineTo(16.6f, 11.1f)
                lineTo(7.4f, 11.1f)
                close()
                moveTo(7.4f, 13.1f)
                lineTo(16.6f, 13.1f)
                lineTo(16.6f, 14.7f)
                lineTo(7.4f, 14.7f)
                close()
                moveTo(7.4f, 16.7f)
                lineTo(13.8f, 16.7f)
                lineTo(13.8f, 18.3f)
                lineTo(7.4f, 18.3f)
                close()
            }
            // Верхний зажим с круглым отверстием.
            path(fill = SolidColor(Color.White), pathFillType = PathFillType.EvenOdd) {
                moveTo(10.3f, 2.3f)
                lineTo(13.7f, 2.3f)
                lineTo(14.5f, 3.6f)
                lineTo(14.5f, 5.5f)
                lineTo(9.5f, 5.5f)
                lineTo(9.5f, 3.6f)
                close()
                moveTo(12.85f, 3.85f)
                arcTo(0.85f, 0.85f, 0f, true, true, 11.15f, 3.85f)
                arcTo(0.85f, 0.85f, 0f, true, true, 12.85f, 3.85f)
                close()
            }
        }
    }

    /** Технологии: изящный 3-орбитный атом со стройными орбитами (1.62f) и точёным ядром (r=2.0f). */
    val TopTechAtom: ImageVector by lazy {
        icon("TopTechAtom") {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 1.62f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                // Вертикальная орбита (90°, как на концептах Visor HUD)
                moveTo(12.0f, 2.6f)
                arcTo(3.65f, 9.4f, 0f, true, true, 12.0f, 21.4f)
                arcTo(3.65f, 9.4f, 0f, true, true, 12.0f, 2.6f)
                // Наклонная орбита (+30°)
                moveTo(3.86f, 7.3f)
                arcTo(9.4f, 3.65f, 30f, true, true, 20.14f, 16.7f)
                arcTo(9.4f, 3.65f, 30f, true, true, 3.86f, 7.3f)
                // Наклонная орбита (-30°)
                moveTo(3.86f, 16.7f)
                arcTo(9.4f, 3.65f, -30f, true, true, 20.14f, 7.3f)
                arcTo(9.4f, 3.65f, -30f, true, true, 3.86f, 16.7f)
            }
            // Компактное чёткое ядро (r = 2.0f), не сливающееся с пересечением орбит.
            path(fill = SolidColor(Color.White)) {
                moveTo(14.0f, 12.0f)
                arcTo(2.0f, 2.0f, 0f, true, true, 10.0f, 12.0f)
                arcTo(2.0f, 2.0f, 0f, true, true, 14.0f, 12.0f)
                close()
            }
        }
    }

    /** Журнал: облегчённый бортовой блокнот с кольцами переплёта, окошком заголовка и строками. */
    val TopJournal: ImageVector by lazy {
        icon("TopJournal") {
            path(fill = SolidColor(Color.White), pathFillType = PathFillType.EvenOdd) {
                // Стройная обложка блокнота без ощущения тяжёлого кирпича.
                moveTo(7.8f, 3.4f)
                lineTo(17.8f, 3.4f)
                curveTo(18.9f, 3.4f, 19.6f, 4.1f, 19.6f, 5.2f)
                lineTo(19.6f, 17.2f)
                curveTo(19.6f, 18.2f, 18.9f, 18.8f, 17.8f, 18.8f)
                lineTo(7.8f, 18.8f)
                close()
                // Окошко-вырез заголовка.
                moveTo(9.9f, 5.8f)
                lineTo(17.3f, 5.8f)
                lineTo(17.3f, 9.4f)
                lineTo(9.9f, 9.4f)
                close()
                // Две деликатные прорези записей для облегчения нижней плашки.
                moveTo(9.9f, 11.7f)
                lineTo(17.3f, 11.7f)
                lineTo(17.3f, 13.1f)
                lineTo(9.9f, 13.1f)
                close()
                moveTo(9.9f, 14.6f)
                lineTo(15.2f, 14.6f)
                lineTo(15.2f, 16.0f)
                lineTo(9.9f, 16.0f)
                close()
            }
            // Деликатный корешок, нижний срез страниц и 3 кольца переплёта.
            path(fill = SolidColor(Color.White)) {
                moveTo(5.1f, 4.8f)
                curveTo(5.1f, 3.9f, 5.7f, 3.4f, 6.5f, 3.4f)
                lineTo(6.7f, 3.4f)
                lineTo(6.7f, 19.9f)
                lineTo(18.9f, 19.9f)
                lineTo(18.9f, 21.2f)
                lineTo(6.5f, 21.2f)
                curveTo(5.6f, 21.2f, 5.1f, 20.6f, 5.1f, 19.6f)
                close()
                moveTo(3.4f, 6.3f)
                lineTo(6.3f, 6.3f)
                lineTo(6.3f, 7.8f)
                lineTo(3.4f, 7.8f)
                close()
                moveTo(3.4f, 10.7f)
                lineTo(6.3f, 10.7f)
                lineTo(6.3f, 12.2f)
                lineTo(3.4f, 12.2f)
                close()
                moveTo(3.4f, 15.1f)
                lineTo(6.3f, 15.1f)
                lineTo(6.3f, 16.6f)
                lineTo(3.4f, 16.6f)
                close()
            }
        }
    }

    /** Настройки: строго центрированная 8-зубчатая шестерня с точёным центральным отверстием. */
    val TopSettingsGear: ImageVector by lazy {
        icon("TopSettingsGear") {
            path(fill = SolidColor(Color.White), pathFillType = PathFillType.EvenOdd) {
                moveTo(10.35f, 2.3f)
                lineTo(13.65f, 2.3f)
                lineTo(14.3f, 4.7f)
                lineTo(15.9f, 5.35f)
                lineTo(18.05f, 4.0f)
                lineTo(20.0f, 5.95f)
                lineTo(18.65f, 8.1f)
                lineTo(19.3f, 9.7f)
                lineTo(21.7f, 10.35f)
                lineTo(21.7f, 13.65f)
                lineTo(19.3f, 14.3f)
                lineTo(18.65f, 15.9f)
                lineTo(20.0f, 18.05f)
                lineTo(18.05f, 20.0f)
                lineTo(15.9f, 18.65f)
                lineTo(14.3f, 19.3f)
                lineTo(13.65f, 21.7f)
                lineTo(10.35f, 21.7f)
                lineTo(9.7f, 19.3f)
                lineTo(8.1f, 18.65f)
                lineTo(5.95f, 20.0f)
                lineTo(4.0f, 18.05f)
                lineTo(5.35f, 15.9f)
                lineTo(4.7f, 14.3f)
                lineTo(2.3f, 13.65f)
                lineTo(2.3f, 10.35f)
                lineTo(4.7f, 9.7f)
                lineTo(5.35f, 8.1f)
                lineTo(4.0f, 5.95f)
                lineTo(5.95f, 4.0f)
                lineTo(8.1f, 5.35f)
                lineTo(9.7f, 4.7f)
                close()
                // Чистое круглое отверстие строго в центре (12, 12), r = 3.9f.
                moveTo(15.9f, 12.0f)
                arcTo(3.9f, 3.9f, 0f, true, true, 8.1f, 12.0f)
                arcTo(3.9f, 3.9f, 0f, true, true, 15.9f, 12.0f)
                close()
            }
        }
    }

    /** Поиск (ГАЛАКТИКА): уплотнённая лупа (кольцо 2.75f, рукоять 3.0f) в вес соседних глифов. */
    val TopSearch: ImageVector by lazy {
        icon("TopSearch") {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 2.75f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(16.15f, 10.4f)
                arcTo(5.75f, 5.75f, 0f, true, true, 4.65f, 10.4f)
                arcTo(5.75f, 5.75f, 0f, true, true, 16.15f, 10.4f)
            }
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 3.0f,
                strokeLineCap = StrokeCap.Round,
            ) {
                moveTo(14.75f, 14.75f)
                lineTo(20.1f, 20.1f)
            }
        }
    }

    /** Закладки (ГАЛАКТИКА): стройный флажок с верхним шлицем, крупной звездой и глубоким вырезом. */
    val TopBookmark: ImageVector by lazy {
        icon("TopBookmark") {
            path(fill = SolidColor(Color.White), pathFillType = PathFillType.EvenOdd) {
                moveTo(6.8f, 3.1f)
                lineTo(17.2f, 3.1f)
                curveTo(17.9f, 3.1f, 18.4f, 3.6f, 18.4f, 4.3f)
                lineTo(18.4f, 21.1f)
                lineTo(12.0f, 16.5f)
                lineTo(5.6f, 21.1f)
                lineTo(5.6f, 4.3f)
                curveTo(5.6f, 3.6f, 6.1f, 3.1f, 6.8f, 3.1f)
                close()
                // Верхний горизонтальный шлиц облегчает верхнюю плашку закладки.
                moveTo(8.3f, 4.9f)
                lineTo(15.7f, 4.9f)
                lineTo(15.7f, 6.1f)
                lineTo(8.3f, 6.1f)
                close()
                // Укрупнённая 5-лучевая звезда-вырез по центру.
                moveTo(12.0f, 7.1f)
                lineTo(13.35f, 9.85f)
                lineTo(16.35f, 10.3f)
                lineTo(14.15f, 12.4f)
                lineTo(14.7f, 15.35f)
                lineTo(12.0f, 13.9f)
                lineTo(9.3f, 15.35f)
                lineTo(9.85f, 12.4f)
                lineTo(7.65f, 10.3f)
                lineTo(10.65f, 9.85f)
                close()
            }
        }
    }

    /** Контурная обводка иконки: 1.6dp в системе координат 24x24. */
    private fun ImageVector.Builder.strokePath(
        block: androidx.compose.ui.graphics.vector.PathBuilder.() -> Unit,
    ) {
        path(
            stroke = SolidColor(Color.White),
            strokeLineWidth = 1.6f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
            pathBuilder = block,
        )
    }

    private inline fun icon(
        name: String,
        block: ImageVector.Builder.() -> Unit,
    ): ImageVector = ImageVector.Builder(
        name = name,
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).apply(block).build()
}

@Composable
fun VisorIcon(
    imageVector: ImageVector,
    tint: Color,
    modifier: Modifier = Modifier,
    size: Dp = 14.dp,
    contentDescription: String? = null,
) {
    Image(
        imageVector = imageVector,
        contentDescription = contentDescription,
        colorFilter = ColorFilter.tint(tint),
        modifier = modifier.size(size),
    )
}
