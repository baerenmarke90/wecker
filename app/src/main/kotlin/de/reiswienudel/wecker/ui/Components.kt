// SPDX-License-Identifier: GPL-3.0-only
package de.reiswienudel.wecker.ui

import androidx.annotation.StringRes
import de.reiswienudel.wecker.R

/** Ein Bestandteil der App mit Lizenz. [file] liegt unter `assets/licenses`. Dieselbe Liste steht ausführlicher in `docs/lizenzen.md`. */
class Component(val id: String, val name: String, @StringRes val purpose: Int, val version: String, val copyright: String, val license: String, val url: String, val file: String)

val Components = listOf(
    Component(
        "fossify", "Fossify Clock", R.string.purpose_fossify, "f4ea4ce880d5", "Copyright Simple Mobile Tools (Tibor Kaputa), Fossify and contributors",
        "GPL-3.0", "https://github.com/FossifyOrg/Clock", "GPL-3.0.txt",
    ),
    Component(
        "androidx", "Jetpack Compose & AndroidX", R.string.purpose_androidx, "Compose BOM 2026.12.00 · Activity 1.13.0 · Lifecycle 2.11.1 · Navigation 2.10.2 · Room 2.8.5 · Core 1.19.0",
        "Copyright The Android Open Source Project", "Apache-2.0", "https://developer.android.com/jetpack", "Apache-2.0.txt",
    ),
    Component(
        "kotlin", "Kotlin & kotlinx", R.string.purpose_kotlin, "Kotlin 2.4.21 · coroutines 1.11.0", "Copyright JetBrains s.r.o. and Kotlin Programming Language contributors",
        "Apache-2.0", "https://kotlinlang.org", "Apache-2.0.txt",
    ),
    Component(
        "lucide", "Lucide", R.string.purpose_lucide, "1.92.0", "Copyright (c) 2026 Lucide Icons and Contributors; Feather: (c) 2013-present Cole Bemis",
        "ISC, MIT", "https://lucide.dev", "Lucide-ISC.txt",
    ),
)
