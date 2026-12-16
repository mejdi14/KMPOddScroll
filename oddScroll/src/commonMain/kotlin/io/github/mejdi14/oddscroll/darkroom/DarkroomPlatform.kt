package io.github.mejdi14.oddscroll.darkroom

import androidx.compose.ui.graphics.ImageBitmap

/** What the platform reports for one notch of a mouse wheel. */
internal expect val wheelNotch: Float

/**
 * Whether a mesh can be drawn straight to the screen. Where it cannot, the
 * still parts are drawn to a bitmap when the eye moves and that goes to the screen.
 */
internal expect val meshesOnScreen: Boolean

/**
 * Says that nothing more will be drawn into this bitmap. Skia keeps a finished
 * bitmap on the GPU, but copies and uploads an open one every time it is drawn.
 */
internal expect fun ImageBitmap.finished(): ImageBitmap
