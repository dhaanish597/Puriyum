package app.puriyum.core.model

/**
 * Marker proving that a phrase selection or safety confirmation came from an explicit user action in the UI (INV-01).
 *
 * Production code has only one implementation, `ClickEvent` in `:core:ui`, which is created inside Compose click
 * handlers. Recognition and gate modules never receive a [SelectionOrigin], so they cannot authorise speech.
 */
public interface SelectionOrigin
