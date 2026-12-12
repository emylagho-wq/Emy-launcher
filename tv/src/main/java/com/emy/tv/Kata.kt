package com.emy.tv

// Kata-kata untuk screensaver (Bahasa Melayu dan English).
object Kata {
    class Q(private val ms: String, private val en: String, private val dariMs: String, private val dariEn: String = dariMs) {
        // Kata-kata sentiasa dalam Bahasa Melayu, walaupun bahasa app ditukar ke English
        val teks get() = ms
        val sumber get() = dariMs
    }

    private const val PM = "Peribahasa Melayu"
    private const val PE = "Malay proverb"

    val SENARAI = listOf(
        Q("Sesungguhnya bersama kesulitan ada kemudahan.",
            "Indeed, with hardship comes ease.", "Surah Al-Insyirah, 94:6"),
        Q("Allah tidak membebani seseorang melainkan sesuai dengan kesanggupannya.",
            "Allah does not burden a soul beyond what it can bear.", "Surah Al-Baqarah, 2:286"),
        Q("Ingatlah, hanya dengan mengingati Allah hati menjadi tenang.",
            "Verily, in the remembrance of Allah do hearts find rest.", "Surah Ar-Ra'd, 13:28"),
        Q("Senyumanmu kepada saudaramu adalah sedekah.",
            "Your smile to your brother is charity.", "Hadis riwayat At-Tirmizi", "Hadith, At-Tirmidhi"),
        Q("Orang yang kuat bukan yang menang bergusti, tetapi yang dapat menahan marah.",
            "The strong one is not the one who wins a wrestle, but the one who controls himself when angry.",
            "Hadis riwayat Al-Bukhari & Muslim", "Hadith, Al-Bukhari & Muslim"),
        Q("Sedikit-sedikit, lama-lama jadi bukit.",
            "Little by little, it becomes a hill.", PM, PE),
        Q("Di mana ada kemahuan, di situ ada jalan.",
            "Where there is a will, there is a way.", PM, "Proverb"),
        Q("Berakit-rakit ke hulu, berenang-renang ke tepian. Bersakit-sakit dahulu, bersenang-senang kemudian.",
            "Pain first, comfort later.", "Pantun Melayu", "Malay pantun"),
        Q("Hendak seribu daya, tak hendak seribu dalih.",
            "If you want it, you find a thousand ways. If not, a thousand excuses.", PM, PE),
        Q("Ikut resmi padi, makin berisi makin tunduk.",
            "Be like the rice stalk: the fuller it grows, the lower it bows.", PM, PE),
        Q("Kalau tak dipecahkan ruyung, manakan dapat sagunya.",
            "No pain, no gain.", PM, PE),
        Q("Bulat air kerana pembetung, bulat manusia kerana muafakat.",
            "Water is shaped by the pipe; people are united by agreement.", PM, PE),
        Q("Genggam bara api biar sampai jadi arang.",
            "Once you hold on, see it through to the end.", PM, PE),
        Q("Yang lepas jadikan sempadan, yang akan datang jadikan harapan.",
            "Let the past be a lesson and the future a hope.", "Pepatah Melayu", PE),
        Q("Perjalanan seribu batu bermula dengan satu langkah.",
            "A journey of a thousand miles begins with a single step.", "Lao Tzu"),
        Q("Masa terbaik untuk menanam pokok ialah 20 tahun lalu. Masa kedua terbaik ialah sekarang.",
            "The best time to plant a tree was 20 years ago. The second best time is now.", "Pepatah Cina", "Chinese proverb"),
        Q("Kebahagiaan bukan sesuatu yang siap sedia. Ia datang daripada tindakan kita sendiri.",
            "Happiness is not something ready made. It comes from your own actions.", "Dalai Lama"),
        Q("Hidup ini seperti menunggang basikal. Untuk kekal seimbang, kita perlu terus bergerak.",
            "Life is like riding a bicycle. To keep your balance, you must keep moving.", "Albert Einstein"),
        Q("Jangan kira hari-hari. Jadikan hari-hari itu bermakna.",
            "Don't count the days. Make the days count.", "Muhammad Ali"),
        Q("Rehat bila penat, bukan berhenti.",
            "Rest when you're tired, don't quit.", "Emy TV"),
        Q("Hari ini mungkin perlahan, tapi kau tetap bergerak ke depan.",
            "Today may be slow, but you are still moving forward.", "Emy TV"),
        Q("Bersyukur dengan yang ada, berusaha untuk yang belum ada.",
            "Be grateful for what you have, work for what you don't.", "Emy TV"),
        Q("Tak perlu sempurna untuk mula. Mula dulu, sempurna kemudian.",
            "You don't need to be perfect to start. Start first, perfect later.", "Emy TV"),
        Q("Secawan kopi, sedikit muzik, dan hati yang tenang. Cukup.",
            "A cup of coffee, a little music, and a calm heart. Enough.", "Emy TV"),
        Q("Langit tak selalu cerah, tapi pelangi datang selepas hujan.",
            "The sky isn't always clear, but rainbows come after the rain.", "Emy TV"),
        Q("Jaga solat, nanti solat jaga kau.",
            "Guard your prayers, and your prayers will guard you.", "Pesanan orang tua", "Elders' advice"),
        Q("Buat baik berpada-pada, buat jahat jangan sekali.",
            "Do good in good measure; never do evil.", PM, PE),
    )
}
