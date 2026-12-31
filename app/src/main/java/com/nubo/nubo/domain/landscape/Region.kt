package com.nubo.nubo.domain.landscape

/** Cómo se construye donde está una ciudad: los continentes, y aparte Oriente Medio, que no se parece al resto de Asia. */
enum class Region {
    EUROPE, AFRICA, AMERICA, ASIA, OCEANIA, MIDDLE_EAST;

    companion object {
        /**
         * Región de una zona horaria IANA, que lo lleva casi siempre en el nombre.
         *
         * Sin zona, Europa: las ciudades del formato antiguo son todas españolas.
         */
        fun of(timeZone: String?): Region = EXCEPTIONS[timeZone] ?: when (timeZone?.substringBefore('/')) {
            "Africa" -> AFRICA
            "America" -> AMERICA
            "Asia" -> ASIA
            "Australia", "Pacific" -> OCEANIA
            else -> EUROPE
        }

        private val MIDDLE_EASTERN = listOf(
            "Aden", "Amman", "Baghdad", "Bahrain", "Beirut", "Damascus", "Dubai", "Gaza", "Hebron",
            "Jerusalem", "Kuwait", "Muscat", "Qatar", "Riyadh", "Tehran",
        )

        /** La Rusia asiática, que se construyó como la europea. */
        private val RUSSIAN = listOf(
            "Anadyr", "Barnaul", "Chita", "Irkutsk", "Kamchatka", "Khandyga", "Krasnoyarsk", "Magadan", "Novokuznetsk",
            "Novosibirsk", "Omsk", "Sakhalin", "Srednekolymsk", "Tomsk", "Ust-Nera", "Vladivostok", "Yakutsk", "Yekaterinburg",
        )

        /** Las que no van con lo que dice su nombre, o llevan el de un océano. */
        private val EXCEPTIONS = MIDDLE_EASTERN.associate { "Asia/$it" to MIDDLE_EAST } +
            RUSSIAN.associate { "Asia/$it" to EUROPE } + mapOf(
            "Europe/Istanbul" to MIDDLE_EAST,
            "Atlantic/Cape_Verde" to AFRICA, "Atlantic/St_Helena" to AFRICA,
            "Atlantic/Bermuda" to AMERICA, "Atlantic/Stanley" to AMERICA,
            "Indian/Antananarivo" to AFRICA, "Indian/Comoro" to AFRICA, "Indian/Mahe" to AFRICA,
            "Indian/Mauritius" to AFRICA, "Indian/Mayotte" to AFRICA, "Indian/Reunion" to AFRICA,
            "Indian/Chagos" to ASIA, "Indian/Christmas" to ASIA, "Indian/Cocos" to ASIA, "Indian/Maldives" to ASIA,
            "Pacific/Galapagos" to AMERICA, "Pacific/Easter" to AMERICA,
            "Africa/Ceuta" to EUROPE, "Asia/Nicosia" to EUROPE, "Asia/Famagusta" to EUROPE,
        )
    }
}
