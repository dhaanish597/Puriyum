package app.puriyum.core.ui.input

import app.puriyum.core.model.SelectionOrigin

/**
 * Proof that a phrase selection or safety confirmation happened inside a UI click handler (INV-01, section 13.7).
 *
 * Feature screens pass [ClickEvent] from `onClick` lambdas when constructing `UserSelection` or `UserTap`.
 * Recognition and gate code cannot access `:core:ui`, so they can never construct a [ClickEvent].
 */
public data object ClickEvent : SelectionOrigin
