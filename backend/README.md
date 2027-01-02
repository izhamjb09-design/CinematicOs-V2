# Backend CinematicOS untuk Smart Life

```
Tablet  →  backend ini  →  Tuya Cloud  →  akaun Smart Life  →  aircond Coway
```

Access ID dan Access Secret Tuya duduk di sini sahaja. APK dan tablet tidak pernah menerimanya, dan backend ini tidak menulis log.

## 1. Tuya: buat projek dan pautkan Smart Life

1. Buka <https://platform.tuya.com> dan daftar (percuma).
2. **Cloud › Development › Create Cloud Project**. Pilih **Smart Home** dan satu **Data Center**.
3. Tambah servis **IoT Core** dan **Authorization Token Management**. Kalau aircond dikawal melalui hub infrared, tambah juga **IR Control Hub Open Service**.
4. Dalam projek itu: **Devices › Link App Account › Add App Account**. Kod QR akan keluar.
5. Dalam app Smart Life: **Me**, ikon imbas di atas, imbas kod itu dan sahkan. Aircond patut muncul di **All Devices**.
   Kalau Tuya kata data center salah, tukar data center di penjuru kanan atas dan imbas semula.
6. Di **Overview**, salin **Access ID** dan **Access Secret**. Jangan hantar kepada sesiapa.

Percubaan IoT Core perlu diperbaharui dari semasa ke semasa di **Service API › IoT Core › Extend Trial Period**. Bila tamat, CinematicOS akan memberitahu.

## 2. Hidupkan backend

[![Deploy to Cloudflare](https://deploy.workers.cloudflare.com/button)](https://deploy.workers.cloudflare.com/?url=https://github.com/izhamjb09-design/CinematicOs-V2/tree/main/backend)

Log masuk Cloudflare (akaun percuma cukup) dan isi tiga nilai:

| Nama | Isi |
|---|---|
| `TUYA_ACCESS_ID` | Access ID dari langkah 1 |
| `TUYA_ACCESS_SECRET` | Access Secret dari langkah 1 |
| `APP_KEY` | Kata laluan yang awak reka sendiri, sekurang-kurangnya 16 aksara |

Selepas siap, Cloudflare beri alamat seperti `cinematicos-aircond.nama.workers.dev`.

Dengan komputer: `cd backend`, `npx wrangler deploy`, kemudian `npx wrangler secret put NAMA` untuk setiap nilai.

## 3. Status integrasi tablet — BELUM SIAP

Backend API ini telah disediakan, tetapi semakan source Android semasa belum menemui halaman **Climate Control**, medan alamat backend, penyimpanan APP_KEY, atau pemanggil API Tuya di dalam aplikasi. Oleh itu, arahan Settings › Climate Control yang lama belum boleh digunakan dan backend ini belum boleh dikawal melalui UI CinematicOS.

**Jangan anggap integrasi penghawa dingin sudah siap.** Langkah pembangunan Android yang masih diperlukan:

1. Tambah kad Climate Control di dalam tab Home (bukan tab utama baharu).
2. Tambah halaman tetapan sambungan yang menyimpan alamat HTTPS dan APP_KEY secara selamat pada peranti.
3. Tambah klien rangkaian dengan timeout, pengendalian offline/ralat dan tanpa menulis APP_KEY ke log.
4. Paparkan hanya datapoint yang backend sahkan boleh dibaca/ditulis.
5. Selepas arahan dihantar, baca semula status peranti; jangan anggap permintaan diterima bermakna aircond sudah berubah.

Sehingga langkah tersebut selesai dan diuji, bahagian tablet dianggap **belum tersedia**.

## Uji backend

- Ujian automatik: `node backend/test/run.mjs` menggunakan Tuya palsu; ia tidak memerlukan akaun atau peranti sebenar.
- Ujian ini mengesahkan laluan backend sahaja, bukan UI Android atau operasi penghawa dingin sebenar.

## Putuskan pautan

1. Dalam CinematicOS: **Unlink**.
2. Di platform.tuya.com: **Devices › Link App Account**, buang akaun itu.
3. Padam worker `cinematicos-aircond` di Cloudflare, atau tukar `APP_KEY` kalau hanya mahu halang tablet lama.

## API

Semua permintaan memerlukan HTTPS dan `Authorization: Bearer APP_KEY`.

| Laluan | Guna |
|---|---|
| `GET /devices` | Semua peranti akaun yang dipautkan |
| `GET /device/ID` | Nama, produk, kategori, datapoint sebenar dan status |
| `GET /state/ID` | Status sekarang |
| `POST /command/ID` `{"commands":{"kod":nilai}}` | Hanya datapoint yang wujud, boleh ditulis dan nilainya dibenarkan |

Token Tuya diperbaharui sendiri sebelum tamat atau bila ditolak. Had: 120 permintaan seminit bagi setiap salinan yang berjalan.
