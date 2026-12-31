package com.vstechlabs.crewroof.ui

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.vstechlabs.crewroof.R
import com.vstechlabs.crewroof.logic.MoneyKind
import com.vstechlabs.crewroof.logic.Role
import com.vstechlabs.crewroof.logic.Shop
import com.vstechlabs.crewroof.logic.Site
import com.vstechlabs.crewroof.logic.SpendKind
import com.vstechlabs.crewroof.logic.Trade
import com.vstechlabs.crewroof.logic.Units
import com.vstechlabs.crewroof.logic.Work

/** The words for what the logic only knows by its code name. */
val WORDS: Map<String, Int> = mapOf(
    Role.WELDER to R.string.role_welder, Role.FABRICATOR to R.string.role_fabricator, Role.HELPER to R.string.role_helper, Role.PAINTER to R.string.role_painter, Role.WORKER to R.string.role_worker,
    Units.SQFT to R.string.unit_sqft, Units.RFT to R.string.unit_rft, Units.KG to R.string.unit_kg, Units.ITEM to R.string.unit_item, Units.DAY to R.string.unit_day, Units.LUMP to R.string.unit_lump,
    Work.GATE to R.string.work_gate, Work.GRILL to R.string.work_grill, Work.CAR_PORCH to R.string.work_car_porch, Work.SHED to R.string.work_shed, Work.ROOFING to R.string.work_roofing,
    Work.RAILING to R.string.work_railing, Work.STAIRCASE to R.string.work_staircase, Work.NEW to R.string.work_new, Work.REPAIR to R.string.work_repair, Work.OTHER to R.string.other,
)

/** An entry of a list in the language of [ctx]; the user's own words stay as typed. */
fun word(ctx: Context, entry: String): String = WORDS[entry]?.let(ctx::getString) ?: entry.trimStart('@')

@Composable
fun word(entry: String): String { LocalConfiguration.current; return word(LocalContext.current, entry) }

val Trade.label: Int
    get() = when (this) {
        Trade.WELDING -> R.string.trade_welding
        Trade.OTHER -> R.string.trade_other
    }

val SpendKind.label: Int
    get() = when (this) {
        SpendKind.MATERIAL -> R.string.material
        SpendKind.TRANSPORT -> R.string.transport
        SpendKind.OTHER -> R.string.other
    }

val MoneyKind.label: Int
    get() = when (this) {
        MoneyKind.ADVANCE -> R.string.advance
        MoneyKind.BONUS -> R.string.bonus
        MoneyKind.CUT -> R.string.cut
        MoneyKind.PAID -> R.string.paid
    }

/** Every kind of work at a site: "Gate, Roofing". */
fun works(ctx: Context, s: Site): String = s.works.joinToString(", ") { word(ctx, it) }

@Composable
fun Site.title(): String { LocalConfiguration.current; return "$client · ${works(LocalContext.current, this)}" }

@Composable
fun Shop.siteName(id: Long) = if (id == Shop.WORKSHOP) stringResource(R.string.workshop) else site(id)?.title() ?: "–"
