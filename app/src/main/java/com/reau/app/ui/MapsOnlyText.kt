// SPDX-License-Identifier: AGPL-3.0-only

package com.reau.app.ui

import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.reau.app.R

/** A text that names the maps-only switch: its title comes from the switch's own string, so the two never differ. */
@Composable
internal fun mapsOnlyText(@StringRes text: Int): String = stringResource(text, stringResource(R.string.maps_only_title))
