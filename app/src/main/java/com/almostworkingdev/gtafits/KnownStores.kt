package com.almostworkingdev.gtafits

/**
 * Stores with special unlock rules, for the My game list. The page-side messages live in the
 * userscript; if its table is edited remotely, this list only changes with the next APK.
 */
object KnownStores {
    data class Store(val id: String, val name: String, val label: String)

    val all = listOf(
        Store("638874329", "Stock 305", "Ultimate only"),
        Store("375274452", "Electric Fang Tattoo", "Ultimate only"),
        Store("717504222", "Sara's Unisex Salon", "Ultimate only"),
        Store("1991736778", "Billie's Gift Shop", "Open from start"),
        Store("1736713558", "Wonder Whale", "Open from start"),
        Store("449669182", "Chuck's Tackle & Shot", "Open from start"),
        Store("2000511885", "Barnacle Beauties", "Open from start"),
        Store("283577974", "The Inked Mermaid", "Open from start"),
        Store("1657168643", "Flip Flop House", "Available early (Key Lento)"),
        Store("565190416", "Key Lento Yard Sale", "Chapter 1 only"),
        Store("1392389049", "Port Gellhorn Yard Sale", "Opens in Chapter 2"),
        Store("1065288401", "Hamlet Thrift", "Opens when you reach Hamlet"),
        Store("546385998", "Dr Froogal", "Opens in Vice-Dale County"),
    )
}
