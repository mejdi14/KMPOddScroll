package com.example.kmp_odd_scroll.showcase.cardwallet

internal enum class BusinessCard(
    val person: String,
    val role: String,
    val company: String,
    val domain: String,
    val note: String,
) {
    Halcyon("Ines Alvarez", "Brand director", "Halcyon", "halcyon.co", "Studio open house"),
    Fieldnote("Mara Chen", "Product lead", "Fieldnote", "fieldnote.app", "Product meetup in Brooklyn"),
    Greco("Sofia Greco", "Illustrator", "Greco Draws", "greco.studio", "Print fair in Milan"),
    Ito("Hana Ito", "Type designer", "Ito Type", "itotype.jp", "Letterpress workshop"),
    North("Jonas Keller", "Head of design", "North Wind", "northwind.io", "Design conference in Berlin"),
    TallGrass("Amara Lewis", "Producer", "Tall Grass Films", "tallgrass.film", "Short film screening"),
    Mesa("Rafael Moreno", "Chef & owner", "Mesa", "mesa.es", "Dinner in Madrid"),
    Lantern("Priya Nair", "Partner", "Lantern Ventures", "lantern.vc", "Founders’ breakfast"),
    Tidepool("Oscar Park", "Developer", "Tidepool", "tidepool.sh", "Creative coding night"),
    Quinn("Zara Quinn", "Writer", "Quinn Copy", "zaraquinn.com", "Book launch in Dublin"),
    Ramos("Diego Ramos", "Musician", "Ramos Trio", "ramostrio.mx", "Jazz night on the terrace"),
    Common("Elif Sahin", "Placemaker", "Common Place", "commonplace.org", "Community garden opening"),
    Frame("Noah Turner", "Photographer", "Frame & Co", "frame.co", "Portrait session"),
    Vidal("Yara Vidal", "Florist", "Vidal Flowers", "vidalflowers.com", "Sunday flower market"),
    Spoken("Mei Wong", "Strategist", "Plain Spoken", "plainspoken.co", "Brand workshop"),
    LowTide("Felix Young", "Surf instructor", "Low Tide", "lowtide.surf", "Lessons in Ericeira"),
    Personal("Alex Rivera", "Designer", "Odd Scroll", "oddscroll.design", "My card");

    val initial get() = person.substringAfterLast(' ').first()
    val email get() = "${person.substringBefore(' ').lowercase()}@$domain"
    val phone get() = "+1 202 555 01${(ordinal + 10)}"
}

internal val contacts = BusinessCard.entries.filterNot { it == BusinessCard.Personal }
