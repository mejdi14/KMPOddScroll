package io.github.mejdi14.oddscroll.hangerrail

import android.os.Build
import androidx.compose.ui.graphics.ImageBitmap

internal actual val wheelNotch: Float = 1f

/** The hardware canvas leaves meshes out before Android 10. */
internal actual val meshesOnScreen: Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q

/** The hardware canvas keeps every bitmap until it changes, so there is nothing to say. */
internal actual fun ImageBitmap.finished(): ImageBitmap = this
