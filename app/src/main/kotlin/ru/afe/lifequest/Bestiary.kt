package ru.afe.lifequest

import android.graphics.Bitmap

/** Three native-resolution keyframes per creature, drawn without filtering at game scale. */
internal object Bestiary {
    private val frames = arrayOfNulls<Bitmap>(Kind.entries.size * 3)

    fun sprite(kind: Kind, frame: Int): Bitmap {
        val key = kind.ordinal * 3 + frame
        return frames[key] ?: run {
            val sprite = Sprite(kind, frame - 1)
            Bitmap.createBitmap(sprite.draw(), sprite.edge, sprite.edge, Bitmap.Config.ARGB_8888)
                .also { frames[key] = it }
        }
    }

    internal class Sprite(val kind: Kind, val step: Int) {
        val edge = if (kind.boss) 64 else 32
        private val data = IntArray(edge * edge)
        private val tones = when (kind) {
            Kind.WOLF -> intArrayOf(0x293668, 0x425f9b, 0x769dda, 0xc3eeff, 0xfaffff)
            Kind.WISP -> intArrayOf(0x4a2d96, 0x7649cc, 0x9c7dff, 0xe7bdff, 0xffefff)
            Kind.YETI -> intArrayOf(0x343568, 0x64639d, 0x8687c5, 0xd1d7fe, 0xffffff)
            Kind.FROST_KING -> intArrayOf(0x192761, 0x304495, 0x4c79ce, 0x65c5f9, 0xcfffff)
            Kind.IMP -> intArrayOf(0x62162b, 0xa92b33, 0xeb3a25, 0xff8736, 0xffca64)
            Kind.PHOENIX -> intArrayOf(0x92202d, 0xe43b20, 0xff721d, 0xffbf22, 0xfff991)
            Kind.BRUTE -> intArrayOf(0x311b3c, 0x573467, 0x91517c, 0xd4827c, 0xffbd9c)
            Kind.DRAGON -> intArrayOf(0x481222, 0x8c1f37, 0xd93722, 0xff8033, 0xffd054)
            Kind.SCARAB -> intArrayOf(0x252469, 0x134882, 0x1486ad, 0x53e6d0, 0xc8ffff)
            Kind.COBRA -> intArrayOf(0x26124c, 0x59327a, 0x9a4f9e, 0xe37dc7, 0xffd0e7)
            Kind.MUMMY -> intArrayOf(0x60363a, 0x97644c, 0xd49d69, 0xffdf96, 0xfff5c2)
            Kind.PHARAOH -> intArrayOf(0x24204c, 0x2d377e, 0x2162a9, 0x2698d7, 0x8ae8ff)
            else -> intArrayOf()
        }

        // Each row describes the left half, right-aligned on the spine. The right
        // half is in shade, with optional offset for walking and swinging limbs.
        private fun layer(y: Int, vararg rows: String, gap: Int = 0, stride: Int = 0) {
            for ((i, row) in rows.withIndex()) {
                for ((j, symbol) in row.withIndex()) {
                    if (symbol == '.') continue
                    val offset = row.length - j + gap
                    for (side in 0..1) {
                        val x = edge / 2 + if (side == 0) -offset else offset - 1
                        val py = y + i + stride * (1 - 2 * side)
                        // Leave a pixel on each side for the silhouette.
                        check(x in 1 until edge - 1 && py in 1 until edge - 1)
                        val color = when (symbol) {
                            in '0'..'4' -> tones[(symbol - '0' - side).coerceAtLeast(0)]
                            'x' -> 0x150f25  // ink
                            'a' -> 0x874329  // bronze
                            'b' -> 0xde8529
                            'c' -> 0xffd452
                            'd' -> 0xfff6bd
                            'e' -> 0x127fb3  // ice
                            'f' -> 0x22ebe5
                            'g' -> 0xbfffff
                            'r' -> 0xdb1f36  // ember
                            's' -> 0xff7228
                            'w' -> 0xffffff
                            else -> error("Unknown pigment $symbol")
                        }
                        data[py * edge + x] = color or 0xff000000.toInt()
                    }
                }
            }
        }

        fun draw(): IntArray {
            if(kind.zone.ordinal>=4) return frontierSprite(kind,step)
            when (kind) {
                Kind.WOLF -> wolf()
                Kind.WISP -> wisp()
                Kind.YETI -> yeti()
                Kind.FROST_KING -> king()
                Kind.IMP -> imp()
                Kind.PHOENIX -> phoenix()
                Kind.BRUTE -> brute()
                Kind.DRAGON -> dragon()
                Kind.SCARAB -> scarab()
                Kind.COBRA -> cobra()
                Kind.MUMMY -> mummy()
                Kind.PHARAOH -> pharaoh()
                else -> error("Forest creatures use the legacy atlas")
            }
            // Trace the outer contour once. This keeps ice and fire legible even
            // over the brightest parts of the arena.
            val ink = data.copyOf()
            for (p in edge until data.size - edge) {
                if (data[p] == 0 && (data[p - 1] != 0 || data[p + 1] != 0 ||
                    data[p - edge] != 0 || data[p + edge] != 0)) ink[p] = 0xff150f25.toInt()
            }
            return ink
        }

        private fun wolf() {
            layer(17,
                "13221111",
                "2233221100",
                "012332211",
                "322110",
                "2210",
                "10"
            )
            layer(20,
                "13210",
                "23210",
                "3211",
                "2211",
                "3311",
                "4432",
                "4x4x2", gap = 3, stride = step
            )
            layer(4 + step,
                "3........",
                "43.......",
                "324......",
                "3x24..334",
                "3xx243334",
                "2xx332232",
                "2x2133223",
                "122211332",
                "321222133",
                "4333xx222",
                "2332xffx2",
                "13223ge01",
                "223343344",
                "3322344xx",
                "2223443xx",
                "11234xxxx",
                "2123wrrs",
                "1233xxx",
                "133443",
                "2233",
                "122",
                "1"
            )
        }

        private fun wisp() {
            layer(9 - step * 3,
                "g......",
                "fg.....",
                "effg...",
                "efffg..",
                "fefefg.",
                "fgegffg",
                ".fefgef",
                "..f.gef",
                "....fe.", gap = 7
            )
            layer(6 + step,
                "g",
                "fg",
                "feg",
                "fgef",
                "3fffe",
                "3223fe",
                "431123fg",
                "43210x112",
                "320xxxxxx",
                "321xxxxxx",
                "31xxffxx",
                "320xfgxx",
                "3210xxxx",
                "1321001f",
                "3211fg",
                "42112f",
                "32113",
                "3221",
                "321",
                ".23",
                ".2"
            )
        }

        private fun yeti() {
            layer(20,
                "112221110",
                "232233210",
                "2321100",
                "3211",
                "33211",
                "43211",
                "4433221", gap = 2, stride = step
            )
            layer(10 + step,
                "3443321",
                "43444321",
                "333433321",
                "4322323331",
                "32212232333",
                "42101121323",
                "32100011223",
                "321111122",
                "2212221",
                "11211"
            )
            layer(14,
                "3432",
                "43221",
                "23131",
                "2221",
                "12211",
                "21121",
                "22111",
                "311211",
                "2120x0",
                "21x0x0",
                "11100", gap = 9, stride = step * 2
            )
            layer(4 + step,
                "4..",
                "4434",
                "g..43434",
                "fg.344334",
                "ef4434333",
                "3eff343433",
                "4ef433211",
                "434322000",
                "3321xx000",
                "4321xffx0",
                "33210ffe0",
                "33211eeee",
                "2323wgxxx",
                "233wxxxx",
                "332wrrr",
                "4333221",
                "232433",
                "32133",
                ".2311",
                ".23",
                ".1"
            )
        }

        private fun king() {
            layer(29,
                "1333321122222222000",
                "33332221111111110000",
                "322211100011111100000",
                "3221100111112221110000",
                "2111001112222111000000",
                "2110012222221100010000",
                "11001222222110001210000",
                "01102223221110001221100",
                "01102223211100012221100",
                "11012332110001222211000",
                "01122332100001222111000",
                "11223321000122221111000",
                "122233210012222111110000",
                "122332100122211112110000",
                "123332101222111122100000",
                "122322102221111221100000",
                "223321012211112211100000",
                "223321012211122211100000",
                "233210122111222211111000",
                "2332101221112221111211000",
                "2322112222112211112211000",
                "2221122232112211122211000",
                "2211122321122111222111100",
                "2221122331122112232111110",
                "12211223321121122321101210",
                "12221122321121233321101210",
                ".2211112231..1233221012220",
                "..11...222....222211.12222"
            )
            layer(22 + step,
                "3433220............",
                "3344433221100000000",
                "233344444332211100000",
                "2333334243444332211100",
                "3222213234323433322110",
                "2110002233322223343221",
                "1211000011111122223321",
                "1221000011222110001231",
                "3211100112232221110043",
                "2211100112221122110334",
                "1110000112211111003341",
                "2232211001111100334411",
                "211222111000003344111",
                "22111222110033441122",
                "2111111003344112222",
                "32222100334411222211",
                "22222100344112222110",
                "1111110022111111111"
            )
            layer(14 - step * 6,
                "g..",
                "gg..",
                "gfg..",
                "gfg..",
                "gefg..",
                "gefg..",
                "ggefg..",
                "ggfefg.",
                "ggfefg.",
                "ggfefg.",
                "ggfefg.",
                "ggfefg.",
                "ggfefg.",
                "ggfefg.",
                "ggfefg.",
                "ggfefg.",
                "ggfefg.",
                "ggfefg.",
                "gfefg..",
                "gfefg..",
                "gefg...",
                "gfg...",
                "gefg..",
                "cddcccbbba",
                "bbbbbbba..",
                "..bbb..",
                "..cb...",
                "..cb...",
                "..cb...",
                "..cb...",
                "..cb...",
                "..cb...",
                "..cb...",
                ".dccb..",
                "..bb...", gap = 21
            )
            layer(39 - step * 6,
                "x43333x.",
                "x4322223x",
                "x33221003x",
                "x22110332x",
                "x2321023xx",
                "x32101231x",
                "x21102211x",
                "x1102121x",
                "x022000x",
                ".xxxxxx", gap = 19
            )
            layer(11 + step,
                "3343333",
                "332244443",
                "3333444433",
                "22233333443",
                "121122233332",
                "121101122211",
                "01111000000",
                "34321100000",
                "23433110000",
                "3343100xxxx",
                "32110xxxxxx",
                "321xfgfxxx",
                "321xgfggx0",
                "3210xeffx0",
                "2311011101",
                "2323432112",
                "12434444432",
                "3432333334",
                "33443222334",
                "4333443332",
                "3233443432",
                "234334443",
                "34323443",
                "3323433",
                ".33443",
                "23343",
                "3343",
                "233",
                "..3"
            )
            layer(3 + step,
                "g",
                "fg",
                "g...gfg",
                "gg..gfg",
                "gfg.egfg",
                "g....gfg.effg",
                "gg...ggfg.eefg",
                "gfg..dgefgdgefg",
                "gfg..ceefgceffg",
                "geeg.ccbbbcceff",
                "geegdcbabaaabbd",
                "geeccbbabccbee",
                "decbaaaaabbeef",
                "dcbccddccbeeff",
                "bcccbbbbbbbefg",
                "bbbbaaabbbbbeef",
                "aaaacccddcbbbbe",
                ".ccbbbaaaabcccd",
                "......bbbbbbb"
            )
            layer(37 + step,
                "cgf",
                "ccefeg",
                "bccbegef",
                "abbcceegf",
                ".abbcceef",
                "..bbbccef",
                "...aabcce",
                ".....abcb",
                ".......ab"
            )
        }

        private fun imp() {
            layer(13 - step * 3,
                "xx....",
                "x11x..",
                "x2121x.",
                "x101211",
                "x100111",
                "x0xx01x",
                "x...xx.", gap = 7
            )
            layer(14 + step,
                "23211",
                "3232221",
                "21222110",
                "21212210",
                "1111bbbc",
                "1211xcxx",
                "11101200",
                "001210"
            )
            layer(19,
                "221",
                "211",
                "220",
                "210",
                "110",
                "3211",
                "43xx", gap = 1, stride = step
            )
            layer(4 + step,
                "d........",
                "dc.......",
                "cdc....3.",
                "bcc...23.",
                "bbc22332",
                "a1333323",
                "12233322",
                "122222212",
                "xx2220121",
                ".xx211112",
                "1xdcxx1x",
                "1xccdxxx",
                "110rrxx1",
                "122dxxxx",
                "122wwwx",
                "2122wxx",
                "012222",
                "0110"
            )
        }

        private fun phoenix() {
            layer(13 + step,
                "1000",
                "22311",
                "211221",
                "22322",
                "232321",
                "2343221",
                "34432321",
                "433433",
                "34.233",
                ".3..43",
                "....4"
            )
            layer(8 - step * 3,
                "4.........",
                "34..4.....",
                "334.34....",
                "2333434...",
                "123433333.",
                "2123343433",
                "1212333334",
                ".222333444",
                ".121222334",
                "..21222122",
                "..21.12111",
                "..1...1211", gap = 5
            )
            layer(5 + step,
                "4",
                "43",
                "343",
                "342",
                "3423",
                "434324",
                "333433",
                "3322344",
                "3212223",
                "321x122",
                "21xdwx2",
                "21xccxb",
                "100xxbc",
                "12323d",
                "232343",
                "123432",
                "12322",
                "210"
            )
        }

        private fun brute() {
            layer(18 + step,
                "232211110",
                "2322322231",
                "112223210",
                "21121bba",
                "2221caba",
                "21011111",
                "101111101"
            )
            layer(22,
                "2210",
                "2210",
                "2110",
                "1110",
                "32110",
                "321000", gap = 2, stride = step
            )
            layer(12 + step,
                "4........",
                "43..3....",
                "343.43...",
                "34133432.",
                "122232210",
                "xc2201110",
                "1bc1c2100",
                "101b10000",
                "11001000.", gap = 6
            )
            layer(18,
                "x22110x",
                "x332211",
                "x22210x",
                "x21100x",
                "xbbbbax",
                "xcbaabx",
                "x33311x",
                "x21210x",
                "x1x1x0x",
                "xxxxxx", gap = 8, stride = step * 2
            )
            layer(4 + step,
                "d........",
                "c........",
                "c....332.",
                "bc..32333",
                "aac222332",
                "abbc12221",
                "aba112322",
                "100112212",
                "111000111",
                "21xxx0010",
                "11xcsxxx",
                "10xsdcxx",
                "110rrsxx",
                "10000xx1",
                "20dxxxx",
                "2xdxxrx",
                "110xxrr",
                "011000",
                "11a11",
                "1ba1",
                ".ba1",
                "..a"
            )
        }

        private fun dragon() {
            layer(12 - step * 6,
                "4..............",
                "43.............",
                "343............",
                "3243...........",
                "333432.........",
                "2234333........",
                "232333232......",
                "21333333122....",
                "2122333231212..",
                "21122323121212.",
                "201223322222121",
                "201222332223332",
                "201223332332223",
                "202333332332322",
                "202333322332332",
                "203333322322333",
                "203343322332333",
                "203343122332233",
                "203342123333233",
                "203431123333233",
                "103431023332223",
                "103331023332223",
                "013331022321122",
                "013321022321022",
                "013221021210022",
                "012210011100011",
                "0111...00....0.",
                ".00............", gap = 16
            )
            layer(32,
                "22222111111100000",
                "222222211111111111",
                "2222222222222222222",
                "32222222222222222221",
                "332322222222222211bb",
                "223221122221111bbbcc",
                "2222111111111bbbcccc",
                "221111111101bbbbcccc",
                "2211111011bbbbbccccc",
                "2111110011aaaabbbbbb",
                "1111100111aabbcccccc",
                "11111001111abbbbbbbb",
                "11111110011aaabbbbbb",
                "11111100011aabbccccc",
                "11111110011aabbbbbbb",
                "11111110011aaabbbbbb",
                "111111111100aabbbbbb",
                "011111111100aaaabbbb",
                "0011111111000aaaaa",
                "00000000000000000"
            )
            layer(43,
                "122222110",
                "2322322211",
                "33322222111",
                "22222121111",
                "22222111110",
                "21111111110",
                "2111111110",
                "121111100",
                "111111000",
                "01222210",
                "1223332110",
                "22222222111",
                "11111111111",
                "d11d11d111",
                "d..d..d", gap = 8, stride = step
            )
            layer(29 - step * 3,
                "3222......",
                "432122222.",
                "33422122221",
                "223122222211",
                "222222111121",
                "221111111110",
                "111111122100",
                "111122221100",
                "122222221100",
                "122223221100",
                "12222221100",
                "11222211100",
                "0111111100",
                "0111111100",
                "0111111100",
                "0122111110",
                "12223322110",
                "122233222110",
                "222112221121",
                "211x111xx11x",
                "21dx21dxx1d",
                "1dcx1dcxdd",
                "d...d...d", gap = 14
            )
            layer(6 + step,
                "d...............",
                "dc..............",
                "cd......d.......",
                "cdc....cd.......",
                "bdc...ccc...433.",
                "bcc..cbcc..43332",
                "bcccacbaaa4333222",
                "abbcbba2222233322",
                "abbbba22222223332",
                "aaaa1222221222333",
                "33002222211222333",
                "33321222112222223",
                "32332222222112222",
                "23233333221111222",
                "22223333333321222",
                "11222223333332111",
                "11111001122333211",
                "2211xxxxxx1122221",
                "2211xddddxxx12211",
                "2110xcccddccx1112",
                ".110xscddddsxx112",
                "21100xxrssssxx122",
                "2211100xxxx112222",
                "21111110112223332",
                "221111101122222222",
                ".211111001110xx22",
                "2200000001100xxx2",
                "210ddxxxxxx11111",
                "110dcddddxxxxxxxx",
                "110dcxxdcxxrxxd",
                "100dxxxcxrsrrx",
                "110xxxrsrrrsr",
                "10xdxrsccccs",
                "100drrsccdc",
                "1001dxsccd",
                "1100111xx",
                "11222222",
                "01111111",
                "000000"
            )
        }

        private fun scarab() {
            layer(8,
                "ca.......",
                "ac.......",
                ".a.......",
                ".a.......",
                ".c.......",
                "cbb......",
                "..ab.....",
                ".........",
                "bbba.....",
                ".abbba...",
                "....ab...",
                ".........",
                "....b....",
                ".abbba...",
                "ca.......",
                "a........", gap = 5, stride = step
            )
            layer(6 + step,
                "f..",
                "ef..",
                "eef",
                "dcbbb",
                "cbabca",
                "3abbbbc",
                "24322221",
                "2211xxx",
                "121xfge",
                "010xxx0",
                "cbbaabbb",
                "3cabccba",
                "43cabcb",
                "f43cabx",
                "ff43cax",
                "33222bx",
                "22211ax",
                "11110a",
                "000aa"
            )
        }

        private fun cobra() {
            layer(20,
                "1221122",
                "232212222110",
                "3223332221221",
                "3111122223221",
                "2211111112111",
                "112222111110",
                "0011111100"
            )
            layer(4 + step,
                "dd",
                "cbc",
                "cbebb",
                "bbefbba",
                "33caeeacbb",
                "32bbabbbbc",
                "22b1122111b",
                "321112233211",
                "321001112221",
                "32c200000001",
                "11cb000xx000",
                "21baa00xfrxx",
                "10abc00xfgfx",
                "11acb100xxxx",
                "1acb1011111",
                "10000011111",
                "110bbbaa",
                "10cbb",
                "10bb",
                "10aa",
                "1cb",
                "1bb"
            )
        }

        private fun mummy() {
            layer(19,
                "112100",
                "1221110",
                "1232210",
                "12211",
                "21110",
                "3211",
                "33321",
                "33221",
                "21100", gap = 1, stride = step
            )
            layer(13 + step,
                "32333322",
                "232332111",
                "3321111121",
                "3111122332",
                "1222333321",
                "1223322110",
                "221101123",
                "112223332",
                "223321110",
                "111122322",
                "1122333"
            )
            layer(14,
                "12322",
                "123321",
                "112110",
                "122321",
                "332110",
                "112210",
                "223211",
                "211110",
                "221100", gap = 8, stride = step * 3
            )
            layer(4 + step,
                "223333",
                "33334333",
                "433333332",
                "332111233",
                "2112333333",
                "122333221",
                "233211111",
                "21xxxxxx0",
                "10xxfffxx",
                "10xxggfxx",
                "1210xxxxx",
                "211000110",
                "322112221",
                "112333321",
                "2333211",
                "22111"
            )
        }

        private fun pharaoh() {
            layer(29,
                "22332222222222211",
                "2232222221111111111",
                "22211111111111111111",
                "22110111122223322111",
                "22211222211111111221",
                "22112222201111100111",
                "11112222110011100011",
                "1111111001001000100",
                "1111110001001000110",
                "111110001001111100",
                "111110001001111100",
                "111111100111110000",
                "111111100111110000",
                "11111110011111000",
                "11111110111111110",
                "11111110111111110",
                "1111111111111110",
                "1111111111111110",
                "1111111111111110",
                "1111111111111110",
                "1122221111111110",
                "1222233221111110",
                "12222332211111100",
                "12222222332211100",
                "1222222222332210",
                "1222233322222210",
                "122222223332210",
                "11122222223310",
                "111222233110",
                "0012222110",
                "0111110"
            )
            layer(22 + step,
                "abb........",
                "cdca.......",
                "cbaca......",
                "ca.ca......",
                "ca.ca......",
                "cbaca......",
                ".bcb.......",
                "..a........",
                "caaccca....",
                ".aa........",
                ".cb........",
                ".cb........",
                ".cb........",
                ".cb........",
                ".cb........",
                ".cb........",
                ".cb........",
                ".cb........",
                ".cb........",
                ".cb........",
                ".cb........",
                ".cb........",
                ".cb........",
                ".cb........",
                ".cb........",
                ".cb........",
                ".cb........",
                ".cb........",
                ".cb........",
                ".cb........",
                ".cb........",
                ".cb........",
                ".cb........",
                ".cb........",
                ".cb........", gap = 19
            )
            layer(32 - step * 4,
                "ddccccbb",
                "ccccbbbbbb",
                "cbbaaabbbaa",
                "aab122223322",
                "011122212221",
                "011112211211",
                "011222112211",
                "111222122211",
                "122221122110",
                "122211122100",
                "aabcbbbccaa",
                "cbbaaaabbaa",
                "babccacccba",
                "0000011111",
                "0110011110",
                "1121011000",
                "011001110", gap = 13
            )
            layer(5 + step,
                "dd",
                "dcbc",
                "cbbabc",
                "abbcddcba",
                "cccccccccb",
                "12222222111",
                "222222211111",
                "ccccccccccccb",
                "cccccccbbbbbbb",
                "222222221111111",
                "2222222211111111",
                "dcccccccccccccccb",
                "ccccccccccbbbbbbb",
                "322222222111111111",
                "322222222111111111",
                "ccccccccccccccccbb",
                "ccccccccccccccccbb",
                "322222221111111111",
                "322222221111111111",
                "ccccccccccccccccbb",
                "ccccccccccccccccbb",
                "322222221111111111",
                "322222221111111111",
                "ccccccccccccccccbb",
                "ccccccccccccccccbb",
                "322222221111111111",
                "322222221111111111",
                "ccccccccccccccccbb",
                "ccccccccccccccccbb",
                "322222221111111111",
                "322222221111111111",
                "dcccccccccccccccbb",
                "ccccccccccccccccb",
                "2222221111111111",
                "222221111111111",
                "ccccbbbaaaabbb",
                "cccccccbbcbbba"
            )
            layer(13 + step,
                "abcbc",
                "bccccccb",
                "bbcccccbbbb",
                "bcccccbbbbbaa",
                "aaaaaaaaaaaaaa",
                "abbccccbbbbcaa",
                ".abccccccbbba",
                "abcccccccbbbb",
                "aaccaaaaaaab",
                "caabbbbbbbbb",
                "aabccbbbbbbb",
                "aabccbbbbbbb",
                "aacccbbbbbbb",
                "bccxbbbbbbbc",
                "abccxxxxxxxxb",
                "abccxxffxxxxb",
                "abbccxxfgffxb",
                "abbccaxxxeeac",
                "aabccbbbaaaac",
                ".abcccbbbaabc",
                "abcccccbbbba",
                "abcccccbbbba",
                ".abcccaaaaaa",
                "abccabbbccc",
                ".abbcbaaaa",
                ".abbcccbb",
                "..abbbaa",
                "...aaaaa"
            )
            layer(8 + step,
                "bb",
                "cdc",
                "cccbc",
                "cbabca",
                "abceeba",
                "bcefgfa",
                "bcffgfa",
                "abcefea",
                ".abccb",
                "..aba",
                "..aba",
                "..aca",
                "..aca",
                "..aba"
            )
            layer(38 + step,
                "a1222221ba",
                "2accccabba",
                "2211111cba",
                "3222222baa",
                "cbcbcbcbca",
                "a2222211ca",
                "3abbbbcba",
                "3ab111cba",
                "ccccbbba",
                "1acccba",
                "11abaa",
                "11aba",
                "abba",
                "ebb",
                "eba",
                "eca",
                "ab"
            )
            layer(43 + step,
                "cbbbaaaaaaaaaaaa",
                "cccccccbbbbeefea",
                "aaaaabbbbbbefeaa",
                "cccbbbbbbbabaaa",
                "bbbaaaaaaaaaaa",
                "aaaaaabbcccba",
                "bbbcdeffcbcccb",
                "bbccbbefcccbbc",
                "ccccbbbaaabccbb",
                "aaaabbcccbaaabbb",
                ".....accbbb....."
            )
            layer(42 - step * 4,
                "xxxxxxx",
                "xccbb11x",
                "xaabb11xx",
                "xcbba111x",
                "xaaa110x",
                "xccba000x",
                "xaba000x",
                "xaa00xx",
                "xxxxx", gap = 18
            )
        }

    }
}
