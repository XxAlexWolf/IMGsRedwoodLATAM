# Redwood IMG

An on-device Android utility to automatically extract the 3 essential `.img` files (**`boot.img`**, **`vendor_boot.img`**, and **`dtbo.img`**) for the **Poco X5 Pro 5G (`redwood`)**, built for the **Poco X5 Pro 5G Latam** community by **@PJRR99**.

Extract directly from your Custom ROM `.zip` (Evolution X, LineageOS, crDroid, PixelOS, and more) or a standalone `payload.bin` without needing a PC.

## Download

Get the latest APK from the [**Releases**](https://github.com/XxAlexWolf/IMGsRedwoodLATAM/releases) page.

## Features

- **Automatic 3-IMG Extraction (`redwood`):** Automatically detects and selects `boot.img`, `vendor_boot.img`, and `dtbo.img` from A/B OTA `payload.bin` archives or direct-IMG `.zip` files.
- **Optional Extra Partitions:** Extract additional partitions (`init_boot`, `vbmeta`, `recovery`, etc.) whenever needed.
- **Device & Integrity Verification:** Reads ROM metadata to verify `redwood` compatibility and validates every extracted image with **SHA-256**.
- **Auto-Save to Downloads:** Copies extracted files directly to `Downloads/RedwoodIMG/` for quick USB transfer to your PC.
- **Easy Sharing:** Share individual `.img` files, all extracted images together, or bundle them into a single **`.ZIP` pack**.
- **Built-in Official Guides:** Quick access to the official AOSP Custom ROM and HyperOS / MIUI & Ports flashing guides.
- **Multi-Language Support (5 Languages):** Instant switching between **Español, English, Português (Brasil), Русский, and Bahasa Indonesia** with no app restart required.
- **Material 3 Expressive & Material You:** Dynamic wallpaper color theming with System, Light, and Dark modes.
- **Privacy-First:** Requires no internet permission and no broad storage permissions.

## How to Use

1. Open **Redwood IMG** and tap **Choose ROM file** in the **Extractor** tab.
2. Select your Custom ROM `.zip` or standalone `payload.bin`.
3. Confirm that `boot.img`, `vendor_boot.img`, and `dtbo.img` are selected and tap **Extract 3 IMGs**.
4. Grab your files from `Downloads/RedwoodIMG/` for PC flashing, or share them from the **Extracted** tab.

## Note About Google Play Protect

When installing a newly signed APK outside the Google Play Store, Android may display a **Google Play Protect** warning. If prompted, tap **More details** → **Install anyway**. This project is completely open source and requests no internet or invasive permissions—anyone can inspect the source code directly in this repository.

## Community & Official Links

- **Official Telegram Channel:** https://t.me/Poco_X5ProLATAM
- **Official Telegram Group:** https://t.me/X5ProLatam
- **AOSP Custom ROMs Flashing Guide:** [Read Guide](https://telegra.ph/Guia-de-flasheoinstalaci%C3%B3n-de-Custom-ROMs-para-el-Poco-X5-Pro-5G-06-23)
- **HyperOS / MIUI & Ports Fastboot Guide:** [Read Guide](https://telegra.ph/Gu%C3%ADa-Definitiva-C%C3%B3mo-instalar-ROMs-de-HyperOS--MIUI-por-Fastboot-02-22)
- **Author:** [@PJRR99](https://t.me/PJRR99)
