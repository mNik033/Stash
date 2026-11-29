package com.stash.feature.home

import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.graphics.vector.group
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.unit.dp
import com.stash.core.common.Log
import com.stash.feature.home.shelves.HomeShelvesViewModel

val LocalPlaylistBrowseViewModelFactory = staticCompositionLocalOf<(String) -> PlaylistBrowseViewModel> {
    { genre -> error("PlaylistBrowseViewModel not provided on Desktop") }
}

/**
 * The authentic single-ink Stash wordmark (same Bungee Shade glyph paths as Android's
 * `wordmark_stash.xml`), filled white and tinted at draw time with `LocalAlbumChrome.current.wordmark`.
 */
val StashWordmarkVector: ImageVector by lazy {
    val white = SolidColor(Color.White)
    val glyphs = listOf(
        0f to "M73 -119Q27 -119 27 -73V44Q27 69 41 81L141 165Q88 182 57.5 219.5Q27 257 27 330V435Q27 525 85 574L215 683Q271 730 373 730H653Q699 730 699 684V565Q699 540 685 528L595 453Q659 439 697.0 400.5Q735 362 735 281V176Q735 85 676 37L547 -71Q490 -119 389 -119ZM518 0Q615 0 670.0 45.5Q725 91 725 176V281Q725 337 705.5 371.0Q686 405 651.0 422.5Q616 440 569 447L420 467Q393 470 393 499Q393 529 420 529H653Q689 529 689 565V684Q689 720 653 720H373Q276 720 221.0 675.0Q166 630 166 544V439Q166 355 208.5 319.5Q251 284 321 273L471 252Q484 251 490.5 243.0Q497 235 497 218Q497 206 490.5 197.5Q484 189 471 189H202Q166 189 166 153V36Q166 0 202 0ZM599 620H377Q335 620 310.0 597.0Q285 574 285 539V457Q285 422 299.0 408.5Q313 395 336 390L547 347Q577 341 596.5 321.5Q616 302 616 249V191Q616 147 586.0 118.5Q556 90 505 90H256V100H505Q552 100 579.0 125.5Q606 151 606 191V249Q606 296 589.5 313.5Q573 331 545 337L334 380Q308 385 291.5 400.5Q275 416 275 457V539Q275 579 303.0 604.5Q331 630 377 630H599Z",
        750f to "M395 -119H233Q187 -119 187 -73V408H50Q4 408 4 454V575Q4 600 18 612L147 721Q158 730 179 730H707Q753 730 753 684V563Q753 538 739 526L609 418Q599 408 578 408H570V36Q570 11 556 -1L426 -109Q416 -119 395 -119ZM524 0Q560 0 560 36V527H707Q743 527 743 563V684Q743 720 707 720H179Q143 720 143 684V563Q143 527 179 527H326V36Q326 0 362 0ZM438 90V620H233V630H653V620H448V90Z",
        1506f to "M254 -109Q244 -119 223 -119H76Q30 -119 30 -73V191Q30 222 39.5 261.5Q49 301 70 355L156 581Q159 590 163.5 596.5Q168 603 173 608L174 609L302 716Q317 730 346 730H615Q661 730 674 691L761 464Q782 410 791.5 370.5Q801 331 801 300V36Q801 11 787 -1L657 -109Q647 -119 626 -119H475Q426 -119 426 -73V57H398V36Q398 11 384 -1ZM388 36V176H565V36Q565 0 604 0H755Q791 0 791 36V300Q791 330 781.5 369.0Q772 408 752 460L665 687Q654 720 615 720H346Q306 720 295 687L208 460Q188 408 178.5 369.0Q169 330 169 300V36Q169 0 205 0H352Q388 0 388 36ZM685 90H675V262H285V90H275V303Q275 331 279.5 354.5Q284 378 292 400L356 564Q367 592 381.0 611.0Q395 630 429 630H527Q560 630 573.5 611.0Q587 592 599 563L668 400Q676 378 680.5 354.5Q685 331 685 303ZM285 272H675V303Q675 330 671.0 353.0Q667 376 659 396L590 559Q579 585 567.0 602.5Q555 620 527 620H429Q399 620 387.0 603.0Q375 586 365 560L301 396Q294 376 289.5 353.0Q285 330 285 303ZM445 510Q452 527 464 527H489Q501 527 508 510L555 358H398Z",
        2336f to "M73 -119Q27 -119 27 -73V44Q27 69 41 81L141 165Q88 182 57.5 219.5Q27 257 27 330V435Q27 525 85 574L215 683Q271 730 373 730H653Q699 730 699 684V565Q699 540 685 528L595 453Q659 439 697.0 400.5Q735 362 735 281V176Q735 85 676 37L547 -71Q490 -119 389 -119ZM518 0Q615 0 670.0 45.5Q725 91 725 176V281Q725 337 705.5 371.0Q686 405 651.0 422.5Q616 440 569 447L420 467Q393 470 393 499Q393 529 420 529H653Q689 529 689 565V684Q689 720 653 720H373Q276 720 221.0 675.0Q166 630 166 544V439Q166 355 208.5 319.5Q251 284 321 273L471 252Q484 251 490.5 243.0Q497 235 497 218Q497 206 490.5 197.5Q484 189 471 189H202Q166 189 166 153V36Q166 0 202 0ZM599 620H377Q335 620 310.0 597.0Q285 574 285 539V457Q285 422 299.0 408.5Q313 395 336 390L547 347Q577 341 596.5 321.5Q616 302 616 249V191Q616 147 586.0 118.5Q556 90 505 90H256V100H505Q552 100 579.0 125.5Q606 151 606 191V249Q606 296 589.5 313.5Q573 331 545 337L334 380Q308 385 291.5 400.5Q275 416 275 457V539Q275 579 303.0 604.5Q331 630 377 630H599Z",
        3086f to "M407 -1 277 -109Q267 -119 246 -119H91Q45 -119 45 -73V575Q45 600 59 612L188 721Q199 730 220 730H375Q421 730 421 684V477H439V575Q439 600 453 612L582 721Q593 730 614 730H769Q815 730 815 684V36Q815 11 801 -1L671 -109Q661 -119 640 -119H485Q439 -119 439 -73V139H421V36Q421 11 407 -1ZM375 0Q411 0 411 36V258H578V36Q578 0 614 0H769Q805 0 805 36V684Q805 720 769 720H614Q578 720 578 684V467H411V684Q411 720 375 720H220Q184 720 184 684V36Q184 0 220 0ZM696 630V90H686V355H302V90H292V630H302V365H686V630Z",
    )
    ImageVector.Builder(
        name = "StashWordmark",
        defaultWidth = 600.dp,
        defaultHeight = 201.dp,
        viewportWidth = 3945f,
        viewportHeight = 1320f,
    ).apply {
        glyphs.forEach { (tx, pathData) ->
            group(translationX = tx, translationY = 1020f, scaleY = -1f) {
                addPath(
                    pathData = PathParser().parsePathString(pathData).toNodes(),
                    fill = white,
                )
            }
        }
    }.build()
}

private val DiscordIconVector: ImageVector by lazy {
    ImageVector.Builder(
        name = "DiscordBrandIcon",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).apply {
        addPath(
            pathData = PathParser().parsePathString(
                "M20.317,4.37a19.79,19.79 0,0 0,-4.885 -1.515,0.07 0.07,0 0,0 -0.078,0.037c-0.21,0.375 -0.444,0.864 -0.608,1.249 -1.845,-0.276 -3.68,-0.276 -5.487,0 -0.164,-0.393 -0.406,-0.874 -0.617,-1.249a0.077,0.077 0,0 0,-0.079 -0.037,19.736 19.736,0 0,0 -4.885,1.515 0.07,0.07 0,0 0,-0.032 0.028C0.533,9.046 -0.32,13.58 0.099,18.058a0.082,0.082 0,0 0,0.031 0.056,19.9 19.9,0 0,0 5.993,3.03 0.078,0.078 0,0 0,0.084 -0.028,14.09 14.09,0 0,0 1.226,-1.994 0.076,0.076 0,0 0,-0.041 -0.106,13.107 13.107,0 0,1 -1.872,-0.892 0.077,0.077 0,0 1,-0.008 -0.128,10.2 10.2,0 0,1 0.372,-0.292 0.074,0.074 0,0 1,0.078 -0.01c3.928,1.793 8.18,1.793 12.062,0a0.074,0.074 0,0 1,0.078 0.01c0.12,0.099 0.246,0.198 0.372,0.292a0.077,0.077 0,0 1,-0.006 0.128,12.298 12.298,0 0,1 -1.873,0.891 0.077,0.077 0,0 0,-0.041 0.107c0.36,0.698 0.772,1.362 1.225,1.993a0.076,0.076 0,0 0,0.084 0.029,19.84 19.84,0 0,0 6.002,-3.03 0.077,0.077 0,0 0,0.031 -0.055c0.5,-5.177 -0.838,-9.674 -3.549,-13.66a0.06,0.06 0,0 0,-0.031 -0.03zM8.02,15.331c-1.183,0 -2.157,-1.085 -2.157,-2.419 0,-1.333 0.955,-2.419 2.157,-2.419 1.21,0 2.176,1.095 2.157,2.419 0,1.333 -0.955,2.419 -2.157,2.419zm7.975,0c-1.183,0 -2.157,-1.085 -2.157,-2.419 0,-1.333 0.955,-2.419 2.157,-2.419 1.21,0 2.176,1.095 2.157,2.419 0,1.333 -0.946,2.419 -2.157,2.419z",
            ).toNodes(),
            fill = SolidColor(Color.White),
        )
    }.build()
}

@Composable
actual fun homeViewModel(): HomeViewModel =
    LocalHomeViewModel.current ?: error("LocalHomeViewModel not provided")

@Composable
actual fun homeShelvesViewModel(): HomeShelvesViewModel =
    LocalHomeShelvesViewModel.current ?: error("LocalHomeShelvesViewModel not provided")

@Composable
actual fun playlistBrowseViewModel(genre: String): PlaylistBrowseViewModel =
    LocalPlaylistBrowseViewModelFactory.current(genre)

@Composable
actual fun rememberWordmarkPainter(): Painter? = rememberVectorPainter(StashWordmarkVector)

@Composable
actual fun rememberVinylRecordPainter(): Painter? = null

@Composable
actual fun rememberDiscordPainter(): Painter? = rememberVectorPainter(DiscordIconVector)

@Composable
actual fun HandleUserMessages(viewModel: HomeViewModel) {
    val snackbar = com.stash.core.ui.components.LocalAppSnackbar.current
    androidx.compose.runtime.LaunchedEffect(viewModel, snackbar) {
        viewModel.userMessages.collect { msg ->
            Log.i("Home", msg)
            snackbar?.show(msg)
        }
    }
}
