# Changelog

## 5.2.2

- Logika unduhan "Unduh & Pasang" dipisah ke `ReleaseDownloader` (murni JVM) dan kini diuji otomatis: alihan seperti GitHub, checksum salah, berkas tak tercantum, alihan ke host asing. Dicoba juga terhadap rilis GitHub sungguhan (APK 5.2.1 terunduh dan checksum cocok). Perilaku tidak berubah; tahap pemasangan lewat PackageInstaller tetap belum diuji di perangkat.

## 5.2.1

- Kotak penjelasan kamera di halaman pengecekan dihapus (disosialisasikan panitia secara langsung).

## 5.2.0

- **"Unduh & Pasang" langsung di aplikasi.** Tombol pembaruan tidak lagi membuka browser (yang membuat aplikasi tersembunyi). APK diunduh di dalam aplikasi dengan bar kemajuan dari rilis resmi GitHub, diperiksa SHA-256-nya terhadap `SHA256SUMS.txt` rilis yang sama, lalu diserahkan ke pemasang sistem. Android tetap meminta siswa menyetujui pemasangan dan hanya menerima APK bertanda tangan sama; setelah selesai aplikasi perlu dibuka kembali. Pertama kali, siswa diminta mengizinkan CBT Teladan memasang aplikasi (pengaturan sistem). Bila gagal atau checksum tidak cocok, tidak ada yang dipasang; tersedia **Coba lagi** dan **Unduh manual lewat browser**.
- Hanya versi dari server ujian yang lebih baru dari yang terpasang dan hanya alamat `github.com` lewat https (termasuk alihan) yang diterima.
- Teknis: berkas baru `SelfUpdate.kt` (aturan murni, diuji) dan `ApkInstaller.kt`; izin `REQUEST_INSTALL_PACKAGES`; workflow rilis mengunggah `SHA256SUMS.txt`. Versi 5.1.0 dan lebih lama tetap harus diperbarui manual satu kali.

## 5.1.0

- **Deteksi aktivitas peserta lewat kamera, sepenuhnya di perangkat.** Tiap 1–5 menit (acak),
  2–3 gambar kecil dari preview kamera depan dianalisis di perangkat (ML Kit, model sudah ada di
  dalam aplikasi) lalu langsung dibuang. Hanya bila gambar berturut-turut sepakat, satu temuan
  dilaporkan ke guru: **tampak tertidur**, **tidak fokus ke layar**, **lebih dari satu wajah**, atau
  **wajah tidak terdeteksi**. Tidak ada gambar yang disimpan atau dikirim; temuan hanya dicatat untuk
  ditinjau guru dan tidak menghitung ke batas pelanggaran. Perangkat lambat otomatis memakai 2 gambar
  atau menonaktifkan deteksi. Bila gambar preview miring di perangkat tertentu, aplikasi mencoba rotasi
  lain agar tidak salah membaca "wajah tidak ada". Tanpa kamera atau izin, ujian tetap berjalan.
  Halaman pengecekan menampilkan pemberitahuan yang menjelaskan hal ini kepada siswa.
- **Kunci keluar.** Bila ujian mewajibkannya (diatur guru atau admin), siswa harus memasukkan kunci dari
  pengawas untuk menutup aplikasi lewat tombol Keluar, baik dari bilah bawah maupun panel peringatan.
  Kunci diperiksa di server; lima kali salah mengunci sementara 60 detik dan setiap percobaan salah
  tercatat untuk guru. Tanpa koneksi aplikasi tidak bisa ditutup sampai terhubung lagi. Tanpa ujian yang
  mewajibkan kunci, keluar seperti biasa. **Butuh server dengan fitur kunci keluar.**
- Pustaka baru: ML Kit Face Detection (menambah ukuran aplikasi beberapa MB). Sematkan layar tetap
  seperti sebelumnya.

## 5.0.3

- Pemberitahuan versi baru: halaman pengecekan perangkat menampilkan kartu "Versi baru tersedia"
  dengan tombol Unduh bila admin sudah mengisi versi terbaru di server (`/app-update`). Selama
  ujian hanya ada penanda kecil "ada versi baru" di bilah bawah. Versi di bawah minimum server
  menampilkan kartu merah (login memang ditolak server sampai diperbarui).
- Gagal memeriksa (offline atau server bermasalah) tidak menampilkan apa pun dan tidak
  mengganggu ujian. Aplikasi hanya memberi tahu; pemasangan tetap manual.

## 5.0.2

- Perbaikan arah kamera depan di tablet yang dipakai lanskap: gambar kini diputar mengikuti
  rotasi layar sehingga tegak (sebelumnya tampil miring), dan disesuaikan ulang saat layar diputar.
- Bila di suatu tablet gambar masih miring, ketuk kotak kamera untuk memutarnya 90 derajat;
  pilihan disimpan. Kotak tetap bisa digeser.

## 5.0.1

- Cermin diri selama ujian, seperti preview webcam di aplikasi Windows: kamera depan tampil
  kecil di pojok layar dengan tanda LIVE. Hanya ditampilkan di layar siswa; gambar tidak
  direkam, tidak disimpan, dan tidak dikirim ke server. Kotaknya bisa digeser.
- Halaman pengecekan perangkat menampilkan baris "Kamera depan" (opsional, tidak memengaruhi
  ringkasan) dan meminta izin kamera. Tanpa kamera atau izin, ujian tetap berjalan tanpa preview.
- Halaman ujian tetap tidak boleh memakai kamera/mikrofon (izin web ditolak).

## 5.0.0

- Halaman pengecekan perangkat dirombak: kartu berikon dengan penanda lulus/peringatan/gagal,
  logo dan nomor versi di atas, serta info perangkat (model, versi Android, prosesor, RAM,
  penyimpanan kosong, ukuran layar, baterai) di samping koneksi, server ujian, dan WebView.
- Bilah informasi dipindah ke bawah dan isinya disamakan dengan taskbar Windows: logo dan
  versi, jaringan, baterai, jam dan tanggal, tombol Refresh dan Keluar berikon.

- Rilis pertama aplikasi Android CBT Teladan, server ujian `https://cbtteladan.com`.
- Sematkan layar wajib selama ujian; panel peringatan bila terlepas atau layar terbagi.
- Tanpa tangkapan/rekam layar, salin/tempel, dan tautan ke luar server ujian.
- Header `X-CBT-Client`/`X-CBT-Version`, User-Agent `CBTTeladan/5.0.0 cbt-teladan/5.0.0`,
  dan tanda tangan `X-CBT-Timestamp`/`X-CBT-Signature` di setiap request ke server ujian.
- Pemeriksaan perangkat: koneksi ke server, baterai, versi WebView.
