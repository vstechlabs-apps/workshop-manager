package com.vstechlabs.workshop.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.vstechlabs.workshop.R
import com.vstechlabs.workshop.logic.MoneyKind
import com.vstechlabs.workshop.logic.Role
import com.vstechlabs.workshop.logic.Shop
import com.vstechlabs.workshop.logic.Site
import com.vstechlabs.workshop.logic.Work

/** The words for what the logic only knows by its code name. */

val Role.label: Int
    get() = when (this) {
        Role.WELDER -> R.string.role_welder
        Role.FABRICATOR -> R.string.role_fabricator
        Role.HELPER -> R.string.role_helper
        Role.PAINTER -> R.string.role_painter
        Role.OTHER -> R.string.other
    }

val Work.label: Int
    get() = when (this) {
        Work.GATE -> R.string.work_gate
        Work.GRILL -> R.string.work_grill
        Work.CAR_PORCH -> R.string.work_car_porch
        Work.SHED -> R.string.work_shed
        Work.ROOFING -> R.string.work_roofing
        Work.RAILING -> R.string.work_railing
        Work.STAIRCASE -> R.string.work_staircase
        Work.OTHER -> R.string.other
    }

val MoneyKind.label: Int
    get() = when (this) {
        MoneyKind.ADVANCE -> R.string.advance
        MoneyKind.BONUS -> R.string.bonus
        MoneyKind.CUT -> R.string.cut
        MoneyKind.PAID -> R.string.paid
    }

@Composable
fun Site.title() = "$client · ${stringResource(work.label)}"

@Composable
fun Shop.siteName(id: Long) = if (id == Shop.WORKSHOP) stringResource(R.string.workshop) else site(id)?.title() ?: "–"
