package com.example.domain

enum class GuideCategory(
    val key: String,
    val label: String
) {
    ALL("all", "Semua"),
    DAILY_CASH("daily_cash", "Kas Harian"),
    EXPENSE_DEBT("expense_debt", "Pengeluaran & Hutang"),
    AI_FEATURES("ai_features", "Fitur AI"),
    REPORT_SYSTEM("report_system", "Laporan & Sistem")
}

enum class GuideActionRoute(
    val buttonLabel: String
) {
    HOME("Buka Beranda"),
    POSITIONS("Buka Menu Pos"),
    EXPENSES("Buka Pengeluaran"),
    CASH_CLOSE("Buka Tutup Kas"),
    DEBTS_RECEIVABLES("Buka Hutang & Piutang"),
    TASKS("Buka Tugas & Pengingat"),
    AI_CONFIG("Buka Konfigurasi AI"),
    QUICK_AI("Buka Input Cepat AI"),
    REPORTS("Buka Laporan"),
    BACKUP("Buka Cadangan Data"),
    APP_UPDATE("Buka Pembaruan Aplikasi"),
    SECURITY("Buka Keamanan PIN"),
    WIDGETS("Buka Pengaturan Widget")
}

data class GuideStep(
    val number: Int,
    val title: String,
    val detail: String
)

data class GuideTopic(
    val id: String,
    val category: GuideCategory,
    val badge: String,
    val title: String,
    val summary: String,
    val steps: List<GuideStep>,
    val tip: String,
    val exampleText: String? = null,
    val keywords: List<String>,
    val actionRoute: GuideActionRoute
)

data class QuickRoutineItem(
    val timeLabel: String,
    val actionTitle: String,
    val detail: String
)

object AppGuideCatalog {

    val quickStartRoutine: List<QuickRoutineItem> = listOf(
        QuickRoutineItem(
            timeLabel = "Pagi / Buka Usaha",
            actionTitle = "Cek target & hutang mendesak",
            detail = "Lihat ringkasan target harian di Beranda dan periksa apakah ada tugas atau cicilan jatuh tempo hari ini."
        ),
        QuickRoutineItem(
            timeLabel = "Siang / Saat Transaksi",
            actionTitle = "Catat pengeluaran dari Penyangga atau Jajan",
            detail = "Setiap keluar uang, pilih sumber dana yang sesuai (Murni Catatan, Dana Penyangga, atau Jajan) agar saldo tetap akurat."
        ),
        QuickRoutineItem(
            timeLabel = "Malam / Tutup Lapak",
            actionTitle = "Bagi pemasukan & lakukan Tutup Kas",
            detail = "Masukkan total pendapatan hari ini di Beranda untuk mengisi pos prioritas, lalu buka Tutup Kas Harian untuk mencocokkan uang fisik."
        )
    )

    val topics: List<GuideTopic> = listOf(
        GuideTopic(
            id = "home_allocation",
            category = GuideCategory.DAILY_CASH,
            badge = "Inti Aplikasi",
            title = "Bagi Pemasukan Otomatis di Beranda",
            summary = "Satu input pendapatan langsung mengisi Pos Prioritas 1 sampai target terpenuhi, lalu sisanya masuk ke Dana Penyangga dan Jajan.",
            steps = listOf(
                GuideStep(
                    number = 1,
                    title = "Pilih tanggal & isi nominal pendapatan",
                    detail = "Di tab Beranda, pastikan tanggal sudah benar lalu ketik pendapatan hari ini atau ketuk chip nominal cepat."
                ),
                GuideStep(
                    number = 2,
                    title = "Ketuk tombol Bagi Sekarang",
                    detail = "Uang mengisi Pos Prioritas 1 terlebih dahulu, berlanjut ke Prioritas 2 dan seterusnya hingga target harian terpenuhi."
                ),
                GuideStep(
                    number = 3,
                    title = "Pantau kekurangan atau sisa lebih",
                    detail = "Jika pendapatan di bawah target, selisihnya dicatat sebagai kekurangan pos. Jika berlebih, kekurangan lama ditutup dulu lalu sisa masuk ke Dana Penyangga & Jajan."
                )
            ),
            tip = "Jika masih ada kekurangan pos padahal saldo Dana Penyangga mencukupi, gunakan tombol Tutup Kekurangan dari Penyangga di Beranda.",
            exampleText = "Target Rp 35.000, masuk Rp 50.000 -> Pos wajib terisi Rp 35.000, sisa Rp 15.000 dibagi ke Penyangga & Jajan sesuai rasio Pengaturan.",
            keywords = listOf("beranda", "pendapatan", "pemasukan", "alokasi", "prioritas", "target", "penyangga", "jajan"),
            actionRoute = GuideActionRoute.HOME
        ),
        GuideTopic(
            id = "positions_budget",
            category = GuideCategory.DAILY_CASH,
            badge = "Pos Wajib",
            title = "Kelola Pos Prioritas, Target Saldo & Pemakaian",
            summary = "Atur urutan pos kebutuhan rutin seperti angsuran atau kulakan, pantau saldo terkumpul, dan catat pemakaian dari pos.",
            steps = listOf(
                GuideStep(
                    number = 1,
                    title = "Tambah atau ubah pos di menu Pos",
                    detail = "Tentukan nama pos, persentase dari total target harian, angka prioritas (1 = paling didahulukan), serta target tabungan bila perlu."
                ),
                GuideStep(
                    number = 2,
                    title = "Pakai saldo saat bayar kewajiban",
                    detail = "Ketuk Catat Pemakaian pada kartu pos ketika uang pos benar-benar dibayarkan (misal setor angsuran atau bayar paket bulanan)."
                ),
                GuideStep(
                    number = 3,
                    title = "Pantau histori & pengembalian saldo",
                    detail = "Jika salah catat pemakaian pos, Anda bisa menghapusnya di Laporan → Ringkasan → Riwayat Pemakaian Pos untuk mengembalikan saldo."
                )
            ),
            tip = "Total seluruh persentase pos wajib tidak boleh melebihi 100%. Sisa persentase di bawah 100% otomatis masuk ke pos Jajan.",
            keywords = listOf("pos", "prioritas", "target saldo", "persentase", "pakai saldo"),
            actionRoute = GuideActionRoute.POSITIONS
        ),
        GuideTopic(
            id = "balance_transfer",
            category = GuideCategory.DAILY_CASH,
            badge = "Baru v2.0",
            title = "Pindah Saldo Antar Pos, Penyangga & Jajan",
            summary = "Geser dana antar Pos Prioritas, Dana Penyangga, dan Saldo Jajan dengan cepat tanpa mengubah riwayat pemasukan.",
            steps = listOf(
                GuideStep(
                    number = 1,
                    title = "Ketuk Pindah Saldo di tab Pos",
                    detail = "Buka tab Pos lalu ketuk tombol Pindah Saldo pada kartu ringkasan atau pilih Pindahkan Saldo dari menu titik tiga pada kartu pos."
                ),
                GuideStep(
                    number = 2,
                    title = "Pilih sumber, tujuan & nominal",
                    detail = "Tentukan kantong asal, kantong tujuan, nominal transfer, serta aktifkan opsi tutup kekurangan pos jika memindahkan dana ke Pos Prioritas."
                ),
                GuideStep(
                    number = 3,
                    title = "Batalkan bila salah input",
                    detail = "Riwayat pemindahan saldo tersimpan rapi di bagian bawah tab Pos dan bisa dibatalkan selama saldo tujuan masih mencukupi."
                )
            ),
            tip = "Seluruh riwayat pindah saldo ikut tersimpan dan dipulihkan otomatis lewat Cadangan JSON.",
            keywords = listOf("pindah saldo", "transfer", "pos", "penyangga", "jajan", "geser saldo", "batalkan"),
            actionRoute = GuideActionRoute.POSITIONS
        ),
        GuideTopic(
            id = "daily_expense_funding",
            category = GuideCategory.EXPENSE_DEBT,
            badge = "Pengeluaran",
            title = "Catat Pengeluaran & Ambil dari Penyangga atau Jajan",
            summary = "Pilih apakah pengeluaran hanya dicatat untuk laporan atau langsung memotong saldo Dana Penyangga maupun Jajan.",
            steps = listOf(
                GuideStep(
                    number = 1,
                    title = "Buka tab Pengeluaran & ketuk Tambah",
                    detail = "Isi nama pengeluaran, nominal, kategori, serta pilih jenis Pribadi atau Modal/Jualan."
                ),
                GuideStep(
                    number = 2,
                    title = "Pilih Sumber Dana yang dipakai",
                    detail = "Pilih Murni Catatan (tidak mengurangi saldo), Dana Penyangga, atau Jajan. Aplikasi otomatis menahan penyimpanan jika saldo sumber tidak cukup."
                ),
                GuideStep(
                    number = 3,
                    title = "Gunakan batas kategori sebagai pengingat",
                    detail = "Atur batas harian/mingguan/bulanan tiap kategori di Pengaturan agar langsung mendapat peringatan saat pengeluaran mendekati batas."
                )
            ),
            tip = "Jika Anda menghapus atau mengurungkan pengeluaran yang mengambil saldo Penyangga/Jajan, saldonya otomatis dikembalikan.",
            exampleText = "Beli plastik kemasan Rp 15.000 -> Jenis: Jualan -> Sumber: Jajan -> Saldo Jajan otomatis berkurang Rp 15.000.",
            keywords = listOf("pengeluaran", "penyangga", "jajan", "saldo kurang", "kategori", "batas", "jualan", "pribadi"),
            actionRoute = GuideActionRoute.EXPENSES
        ),
        GuideTopic(
            id = "template_cash_close",
            category = GuideCategory.DAILY_CASH,
            badge = "Harian",
            title = "Template Rutin & Tutup Kas Harian",
            summary = "Catat transaksi berulang dengan satu ketukan dan cocokkan uang fisik laci di akhir hari.",
            steps = listOf(
                GuideStep(
                    number = 1,
                    title = "Simpan transaksi rutin jadi template",
                    detail = "Di tab Pengeluaran, buat Template Rutin untuk pemasukan atau pengeluaran yang sering berulang agar bisa dicatat ulang tanpa mengetik lagi."
                ),
                GuideStep(
                    number = 2,
                    title = "Buka Tutup Kas Harian saat selesai bekerja",
                    detail = "Ketuk menu kiri atas → Tutup Kas Harian (atau dari ringkasan Laporan), lalu isi kas awal laci dan hitung uang fisik saat ini."
                ),
                GuideStep(
                    number = 3,
                    title = "Periksa selisih kas otomatis",
                    detail = "Aplikasi menghitung pemasukan dan pengeluaran hari itu untuk memastikan kas cocok pas atau langsung menampilkan selisih lebih/kurangnya."
                )
            ),
            tip = "Tutup Kas Harian membantu mendeteksi uang tercecer atau transaksi yang lupa dicatat sebelum hari berganti.",
            keywords = listOf("template", "rutin", "tutup kas", "rekonsiliasi", "kas laci", "selisih"),
            actionRoute = GuideActionRoute.CASH_CLOSE
        ),
        GuideTopic(
            id = "debts_receivables",
            category = GuideCategory.EXPENSE_DEBT,
            badge = "Hutang & Piutang",
            title = "Hutang, Piutang, Rekap Bersih & Tagih WhatsApp",
            summary = "Kelola hutang maupun piutang per orang, pantau selisih bersih antar dua arah, catat cicilan, dan kirim pengingat lewat WhatsApp.",
            steps = listOf(
                GuideStep(
                    number = 1,
                    title = "Buka menu kiri atas → Hutang & Piutang",
                    detail = "Pilih tab Hutang Saya atau Piutang, isi nama orang, nominal, jatuh tempo, dan atur dampak ke saldo Penyangga atau Jajan."
                ),
                GuideStep(
                    number = 2,
                    title = "Cek Rekap Bersih per Orang",
                    detail = "Buka kartu Rekap Bersih per Orang untuk melihat selisih otomatis jika satu orang memiliki catatan hutang dan piutang sekaligus."
                ),
                GuideStep(
                    number = 3,
                    title = "Catat cicilan atau kirim tagihan WhatsApp",
                    detail = "Ketuk Bayar/Terima Cicilan untuk memperbarui sisa, atau tekan tombol WA untuk menyunting pesan pengingat lalu langsung kirim via WhatsApp."
                )
            ),
            tip = "Anda bisa mengisi nomor WhatsApp opsional (seperti 0812...) agar langsung diarahkan ke ruang obrolan penerima, atau bagikan teks pesan secara umum.",
            keywords = listOf("hutang", "piutang", "cicilan", "lunas", "nama orang", "rekap bersih", "selisih", "whatsapp", "wa", "tagih", "penyangga", "jajan"),
            actionRoute = GuideActionRoute.DEBTS_RECEIVABLES
        ),
        GuideTopic(
            id = "tasks_reminders",
            category = GuideCategory.EXPENSE_DEBT,
            badge = "Pengingat",
            title = "Atur Tugas & Notifikasi Pengingat",
            summary = "Jadwalkan pengingat belanja, setor tabungan, atau tagihan rutin agar tidak terlewat.",
            steps = listOf(
                GuideStep(
                    number = 1,
                    title = "Buat pengingat baru di tab Tugas",
                    detail = "Tentukan judul, kategori pengingat, tanggal serta jam jatuh tempo, dan apakah berulang harian/mingguan/bulanan."
                ),
                GuideStep(
                    number = 2,
                    title = "Pilih waktu pengingat sebelum jatuh tempo",
                    detail = "Centang opsi seperti tepat waktu, 1 jam sebelum, atau H-1 agar notifikasi muncul lebih awal."
                ),
                GuideStep(
                    number = 3,
                    title = "Aktifkan izin notifikasi di Pengaturan",
                    detail = "Buka Pengaturan → Notifikasi dan ketuk Izinkan notifikasi agar pengingat tetap berbunyi meski aplikasi sedang ditutup."
                )
            ),
            tip = "Jika aplikasi sempat tertutup saat jadwal tiba, pengingat yang terlewat otomatis ditampilkan ketika Anda membuka aplikasi lagi.",
            keywords = listOf("tugas", "pengingat", "notifikasi", "jatuh tempo", "jadwal"),
            actionRoute = GuideActionRoute.TASKS
        ),
        GuideTopic(
            id = "ai_api_setup",
            category = GuideCategory.AI_FEATURES,
            badge = "Wajib Diatur",
            title = "Pasang API Key, Base URL & Import Model AI",
            summary = "Fitur AI memakai API Key dan Base URL Anda sendiri untuk Gemini, OpenAI-compatible, atau Claude, lengkap dengan tombol Import Model otomatis.",
            steps = listOf(
                GuideStep(
                    number = 1,
                    title = "Pilih Preset atau isi Base URL",
                    detail = "Buka Pengaturan → Konfigurasi AI, ketuk preset cepat (Gemini, OpenAI, Claude, OpenRouter) atau ketik Base URL endpoint serta pilih Format API."
                ),
                GuideStep(
                    number = 2,
                    title = "Masukkan API Key pribadi",
                    detail = "Tempel API Key Anda di kolom API Key lalu ketuk Simpan Key & URL. Key disimpan lokal di perangkat saja dan disamarkan."
                ),
                GuideStep(
                    number = 3,
                    title = "Klik Import Model Otomatis & pilih model",
                    detail = "Ketuk Import Model Otomatis untuk menarik daftar model aktif dari penyedia, cari/pilih salah satu model, atau ketik ID model manual lalu ketuk Terapkan Model."
                )
            ),
            tip = "Jika fitur AI dibuka sebelum key & model diatur, aplikasi menampilkan tombol pintasan menuju Konfigurasi AI ini.",
            exampleText = "Default Gemini: https://generativelanguage.googleapis.com/v1beta | Contoh model: gemini-2.5-flash / gpt-4o-mini",
            keywords = listOf("ai", "api key", "base url", "import model", "gemini", "openai", "claude", "openrouter", "konfigurasi"),
            actionRoute = GuideActionRoute.AI_CONFIG
        ),
        GuideTopic(
            id = "ai_quick_and_advice",
            category = GuideCategory.AI_FEATURES,
            badge = "Asisten AI",
            title = "Input Cepat AI (Teks / Struk) & Saran Keuangan",
            summary = "Ubah catatan bebas atau foto struk menjadi draf pengeluaran siap simpan, serta dapatkan tips keuangan dari data transaksi Anda.",
            steps = listOf(
                GuideStep(
                    number = 1,
                    title = "Tulis catatan atau unggah foto struk",
                    detail = "Buka menu kiri atas → Input Cepat AI, lalu ketik pengeluaran secara bebas atau ambil/pilih foto struk belanja."
                ),
                GuideStep(
                    number = 2,
                    title = "Tinjau draf sebelum disimpan",
                    detail = "Ketuk Analisis, lalu periksa nama item, nominal, jenis, kategori, dan sumber dana (Penyangga/Jajan) sebelum menekan Konfirmasi."
                ),
                GuideStep(
                    number = 3,
                    title = "Minta Saran Keuangan Harian",
                    detail = "Buka tab Laporan → Ringkasan lalu ketuk Minta Saran Hari Ini pada kartu Saran Keuangan Harian."
                )
            ),
            tip = "Anda juga bisa mengirim isi Catatan Harian langsung ke Input Cepat AI lewat tombol kirim ke AI di layar Catatan Harian.",
            exampleText = "\"Bensin 25rb, makan siang 18rb, dan kulak gula 45rb\"",
            keywords = listOf("input cepat", "struk", "foto", "saran keuangan", "catatan harian", "ai"),
            actionRoute = GuideActionRoute.QUICK_AI
        ),
        GuideTopic(
            id = "reports_backup",
            category = GuideCategory.REPORT_SYSTEM,
            badge = "Laporan & Data",
            title = "Baca Laporan, Ekspor PDF & Cadangan JSON",
            summary = "Lihat tren pemasukan, laba jualan, dan ekspor laporan rapi atau cadangkan seluruh data sebelum ganti perangkat.",
            steps = listOf(
                GuideStep(
                    number = 1,
                    title = "Filter periode di tab Laporan",
                    detail = "Pilih tampilan Mingguan, Bulanan, atau Semua Waktu untuk melihat riwayat transaksi maupun ringkasan grafik."
                ),
                GuideStep(
                    number = 2,
                    title = "Ekspor PDF atau bagikan ringkasan",
                    detail = "Pada Laporan → Ringkasan, gunakan tombol cepat PDF, TXT, atau Bagikan untuk menyimpan laporan periode aktif."
                ),
                GuideStep(
                    number = 3,
                    title = "Simpan Cadangan JSON secara berkala",
                    detail = "Buka Pengaturan → Cadangan Data → Ekspor JSON untuk mencadangkan semua pos, transaksi, hutang, dan catatan, lalu gunakan Impor JSON untuk memulihkan."
                )
            ),
            tip = "Cadangan JSON tidak menyertakan PIN kunci aplikasi maupun API Key AI demi menjaga keamanan rahasia Anda.",
            keywords = listOf("laporan", "grafik", "pdf", "csv", "json", "cadangan", "ekspor", "impor", "backup"),
            actionRoute = GuideActionRoute.REPORTS
        ),
        GuideTopic(
            id = "cashflow_calendar",
            category = GuideCategory.REPORT_SYSTEM,
            badge = "Baru v2.0",
            title = "Kalender Arus Kas Harian & Progres Target",
            summary = "Pantau hari mana target harian terpenuhi, hari kurang target, dan riwayat tutup kas dalam grid kalender bulanan.",
            steps = listOf(
                GuideStep(
                    number = 1,
                    title = "Buka dari Beranda atau Laporan",
                    detail = "Ketuk chip Kalender di kartu Status Hari Ini pada Beranda, atau buka tab Laporan → Ringkasan lalu gulir ke Kalender Arus Kas."
                ),
                GuideStep(
                    number = 2,
                    title = "Baca warna status tiap tanggal",
                    detail = "Hijau menandakan target harian terpenuhi, kuning berarti pemasukan belum mencapai target, dan merah untuk hari dengan pengeluaran saja."
                ),
                GuideStep(
                    number = 3,
                    title = "Ketuk tanggal untuk rincian & pintasan",
                    detail = "Pilih tanggal mana saja guna melihat pemasukan, pengeluaran, dan selisih tutup kas hari itu, atau langsung catat masuk/keluar di tanggal tersebut."
                )
            ),
            tip = "Gunakan panah bulan kiri/kanan di header kalender untuk membandingkan konsistensi target antar bulan.",
            keywords = listOf("kalender", "arus kas", "harian", "bulanan", "target", "progres", "tutup kas"),
            actionRoute = GuideActionRoute.REPORTS
        ),
        GuideTopic(
            id = "home_widget",
            category = GuideCategory.REPORT_SYSTEM,
            badge = "Baru v2.0",
            title = "Widget Layar Utama, Mode Privasi & Pasang Cepat",
            summary = "Pilih 4 ukuran widget (Utama 4×2, Ringkas + AI 2×1, Daftar Pos 4×3, Tagihan & Hutang 4×2) lengkap dengan tombol mata sensor saldo.",
            steps = listOf(
                GuideStep(
                    number = 1,
                    title = "Pasang langsung dari Pengaturan → Widget",
                    detail = "Buka menu samping → Widget Layar Utama, lalu ketuk Pasang ke Layar Utama pada jenis widget yang Anda inginkan."
                ),
                GuideStep(
                    number = 2,
                    title = "Atur tema & info ringkas widget",
                    detail = "Pilih tema Ikuti Sistem, Terang, atau Gelap serta tampilan ringkas Target Hari Ini atau Kekurangan Pos di Widget Utama."
                ),
                GuideStep(
                    number = 3,
                    title = "Sembunyikan saldo dengan tombol mata",
                    detail = "Ketuk ikon mata langsung di pojok atas widget kapan saja untuk menyamarkan atau menampilkan kembali nominal rupiah di layar utama."
                )
            ),
            tip = "Widget Ringkas 2×1 menyediakan pintasan langsung ke + Masuk, + Keluar, dan Catat AI tanpa membuka beranda terlebih dahulu.",
            keywords = listOf("widget", "layar utama", "homescreen", "pintasan", "catat cepat", "saldo", "penyangga", "jajan", "privasi", "sensor", "pos", "tagihan"),
            actionRoute = GuideActionRoute.WIDGETS
        ),
        GuideTopic(
            id = "security_and_update",
            category = GuideCategory.REPORT_SYSTEM,
            badge = "Keamanan & Update",
            title = "Kunci Aplikasi PIN & Update APK Otomatis",
            summary = "Lindungi aplikasi di HP dengan PIN/sidik jari dan perbarui APK terbaru langsung dari dalam aplikasi tanpa memasang tautan repo.",
            steps = listOf(
                GuideStep(
                    number = 1,
                    title = "Aktifkan Kunci Aplikasi (opsional)",
                    detail = "Buka Pengaturan → Keamanan untuk menyalakan PIN 4–6 digit, pilih waktu kunci otomatis, dan daftarkan sidik jari bila didukung."
                ),
                GuideStep(
                    number = 2,
                    title = "Cek rilis otomatis atau manual",
                    detail = "Aplikasi otomatis memeriksa pembaruan resmi di Beranda, atau ketuk Pengaturan → Pembaruan Aplikasi → Cek Pembaruan Sekarang."
                ),
                GuideStep(
                    number = 3,
                    title = "Unduh & pasang langsung di aplikasi",
                    detail = "Saat versi baru tersedia, ketuk Update Sekarang untuk mengunduh APK dengan progres langsung lalu konfirmasi pemasangan lewat dialog Android."
                )
            ),
            tip = "Saat ada rilis baru terdeteksi, kartu peringatan langsung muncul di Beranda dan titik merah penanda tampil di menu Sidebar.",
            exampleText = null,
            keywords = listOf("pin", "sidik jari", "keamanan", "update", "apk", "github", "rilis", "pembaruan"),
            actionRoute = GuideActionRoute.APP_UPDATE
        )
    )

    fun filterTopics(
        query: String,
        category: GuideCategory
    ): List<GuideTopic> {
        val cleanQuery = query.trim().lowercase()
        return topics.filter { topic ->
            val matchesCategory = category == GuideCategory.ALL || topic.category == category
            if (!matchesCategory) return@filter false
            if (cleanQuery.isEmpty()) return@filter true

            val matchesHeader = topic.title.lowercase().contains(cleanQuery) ||
                topic.summary.lowercase().contains(cleanQuery) ||
                topic.badge.lowercase().contains(cleanQuery) ||
                topic.tip.lowercase().contains(cleanQuery) ||
                (topic.exampleText?.lowercase()?.contains(cleanQuery) == true)
            val matchesKeywords = topic.keywords.any { it.lowercase().contains(cleanQuery) }
            val matchesSteps = topic.steps.any {
                it.title.lowercase().contains(cleanQuery) || it.detail.lowercase().contains(cleanQuery)
            }
            matchesHeader || matchesKeywords || matchesSteps
        }
    }
}
