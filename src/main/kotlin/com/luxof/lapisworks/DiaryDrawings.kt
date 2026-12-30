package com.luxof.lapisworks

import at.petrak.hexcasting.api.casting.PatternShapeMatch
import at.petrak.hexcasting.api.casting.eval.CastingEnvironment
import at.petrak.hexcasting.api.casting.math.HexDir
import at.petrak.hexcasting.api.casting.math.HexPattern
import org.joml.Random

internal enum class DiaryDrawings(
    val discovery: String, val actionPrefix: String, specs: List<Pair<String, HexDir>>,
) {
    INFUSION("rediscover_flay_artmind", "flay_artmind", listOf(
        "ewewedwqwqqwqwqaeqe" to HexDir.SOUTH_EAST,
        "ewewedwqwaqaedqdeaqdewewe" to HexDir.SOUTH_EAST,
        "ewewedwqwqqwqwqaeqeqaqeqeqa" to HexDir.SOUTH_EAST,
        "ewewedwqwaqaeweeeweaqdedaeade" to HexDir.SOUTH_EAST,
        "ewewedwqwaqeqwqadqwqwqdaqeqwqwq" to HexDir.SOUTH_EAST,
    )),
    HASTEN_NATURE("rediscover_hastenature", "hastenature", listOf(
        "awawwwdwdww" to HexDir.NORTH_EAST,
        "qwdedwqqwdedweawawwwdwdww" to HexDir.WEST,
        "wawqwaweawawwwdwdww" to HexDir.WEST,
        "awwdedwwawwdedweawawwwdwdww" to HexDir.NORTH_WEST,
        "aaqawawweddedwdww" to HexDir.NORTH_WEST,
        "aeaeaeaeaeadawawwwdwdww" to HexDir.NORTH_WEST,
    )),
    QUENCHED_INDIGO("rediscover_quenched_indigo", "quenched_indigo", listOf(
        "qqqadwawdaqqwqawaawaa" to HexDir.SOUTH_EAST,
        "wqaqwadaqqwwqqadwa" to HexDir.SOUTH_WEST,
        "deadawdwadaedqdeaeewddwaddqeaedewwwww" to HexDir.NORTH_WEST,
        "deeedeqdawdwadeeqdqedwwwqedqdedawwqwwqwwqwwqwwqww" to HexDir.NORTH_WEST,
        "qawwqeaeqwwaqqqaqeqdaadqwedeeawdwa" to HexDir.NORTH_WEST,
        "qawwqwwqwwaqaedewwwawweqaqdawdwa" to HexDir.NORTH_WEST,
    )),
    ENCHANTED_SENTINEL("rediscover_enchsent", "create_enchsent", listOf(
        "aqaeawdwwwdwqwdwwwdweqqaqwedeewqded" to HexDir.NORTH_WEST,
        "aqaeawdwwwdwqwdwwwdwewweaqa" to HexDir.NORTH_WEST,
        "wdwewdwwwdwwwdwqwdwwwdw" to HexDir.NORTH_EAST,
        "aqaeawdwwwdwqwdwwwdweqaawddeweaqa" to HexDir.NORTH_WEST,
        "wdwwwdwqwdwwwdweqaawdde" to HexDir.NORTH_WEST,
        "wdwwwdwqwdwwwdwweeeee" to HexDir.NORTH_WEST,
    ));

    val drawings = specs.map { (angles, dir) -> HexPattern.fromAngleString(angles, dir) }

    fun selected(worldSeed: Long): Int {
        val random = Random(worldSeed)
        var patternSeed = 0
        for (iteration in -1 until (worldSeed % 13).toInt()) patternSeed = random.nextInt(32_767)
        val bucket = patternSeed % drawings.size
        // The original selector maps both buckets 4 and 5 to index 2 and never selects index 3.
        if (this == QUENCHED_INDIGO && bucket == 5) return 3
        val variantSeed = Random(bucket.toLong()).nextInt(32_767)
        return Random(variantSeed.toLong()).nextInt(32_767) % drawings.size
    }

    companion object {
        private val variants = entries.flatMap { family ->
            family.drawings.indices.map { index -> Lapisworks.id("${family.actionPrefix}$index") to (family to index) }
        }.toMap()

        @JvmStatic
        fun restrict(match: PatternShapeMatch, env: CastingEnvironment): PatternShapeMatch {
            val key = (match as? PatternShapeMatch.Normal)?.key?.identifier() ?: return match
            val (family, index) = variants[key] ?: return match
            return if (family.selected(env.world.server.overworld().seed) == index) match else PatternShapeMatch.Nothing()
        }
    }
}
