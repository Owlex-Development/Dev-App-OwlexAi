#!/usr/bin/env python3
"""Writes ui/theme/Brands.kt from Simple Icons SVGs (CC0, simpleicons.org).

Usage: gen_brands.py <folder with <slug>.svg files>
Each entry of BRANDS is (Kotlin name, slug, brand colour from simple-icons.json).
"""
import re, sys, os

BRANDS = [
    ("GitHub", "github", "181717"),
    ("HuggingFace", "huggingface", "FFD21E"),
    ("Cloudflare", "cloudflare", "F38020"),
    ("Stripe", "stripe", "635BFF"),
    ("Supabase", "supabase", "3FCF8E"),
    ("Linear", "linear", "5E6AD2"),
    ("Notion", "notion", "000000"),
    ("Brave", "brave", "FB542B"),
    ("DuckDuckGo", "duckduckgo", "DE5833"),
    ("Sentry", "sentry", "362D59"),
    ("Git", "git", "F03C2E"),
    ("Mcp", "modelcontextprotocol", "000000"),
]

folder = sys.argv[1]
out = os.path.join(os.path.dirname(__file__), "..", "app/src/main/java/com/owlex/ai/ui/theme/Brands.kt")
lines = [
    "package com.owlex.ai.ui.theme",
    "",
    "import androidx.compose.ui.graphics.Color",
    "import androidx.compose.ui.graphics.SolidColor",
    "import androidx.compose.ui.graphics.vector.ImageVector",
    "import androidx.compose.ui.graphics.vector.addPathNodes",
    "import androidx.compose.ui.unit.dp",
    "",
    "/**",
    " * Logos of the services connectors reach, from Simple Icons (CC0, simpleicons.org), with",
    " * each brand's own colour. Written by tools/gen_brands.py: do not edit by hand.",
    " */",
    "object Brands {",
    "    class Brand(val name: String, val color: Color, private val path: String) {",
    "        val icon: ImageVector by lazy {",
    "            ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f)",
    "                .addPath(addPathNodes(path), fill = SolidColor(Color.Black))",
    "                .build()",
    "        }",
    "    }",
    "",
]
for name, slug, hexc in BRANDS:
    svg = open(os.path.join(folder, slug + ".svg")).read()
    d = re.search(r'<path d="([^"]+)"', svg).group(1)
    lines.append(f'    val {name} = Brand("{name}", Color(0xFF{hexc}), "{d}")')
lines.append("")
lines.append("    val all = listOf(" + ", ".join(n for n, _, _ in BRANDS) + ")")
lines.append("    fun byName(name: String?): Brand? = all.firstOrNull { it.name == name }")
lines.append("}")
open(out, "w").write("\n".join(lines) + "\n")
print("Wrote", len(BRANDS), "brands to", os.path.normpath(out))
