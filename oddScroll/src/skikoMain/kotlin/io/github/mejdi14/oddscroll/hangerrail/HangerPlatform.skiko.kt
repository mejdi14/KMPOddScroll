package io.github.mejdi14.oddscroll.hangerrail

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asSkiaBitmap

internal actual fun ImageBitmap.finished(): ImageBitmap = apply { asSkiaBitmap().setImmutable() }
