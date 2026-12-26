// Empty stand-ins with the package names of two streaming apps, used only on the test emulator
plugins { id("com.android.application") version "8.5.2" }
android {
    namespace = "test.stub"; compileSdk = 34
    defaultConfig { minSdk = 29; targetSdk = 34; manifestPlaceholders["host"] = "none.invalid"; manifestPlaceholders["library"] = "true"; manifestPlaceholders["maker"] = "false"; manifestPlaceholders["shop"] = "none" }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
    flavorDimensions += "app"
    productFlavors {
        create("viu") { dimension = "app"; applicationId = "com.vuclip.viu"; manifestPlaceholders["label"] = "Viu" }
        create("ytmusic") { dimension = "app"; applicationId = "com.google.android.apps.youtube.music"; manifestPlaceholders["label"] = "YT Music" }
        create("tube") { dimension = "app"; applicationId = "test.tube"; manifestPlaceholders["label"] = "TubeUji"; manifestPlaceholders["maker"] = "true"; manifestPlaceholders["host"] = "www.youtube.com" }
        create("kids") { dimension = "app"; applicationId = "com.google.android.apps.youtube.kids"; manifestPlaceholders["label"] = "KidsUji"; manifestPlaceholders["host"] = "www.youtubekids.com" }
        create("gbox") { dimension = "app"; applicationId = "com.gbox.android"; manifestPlaceholders["label"] = "GBox"; manifestPlaceholders["library"] = "false" }
        create("gspace") { dimension = "app"; applicationId = "com.gspace.android"; manifestPlaceholders["label"] = "Gspace"; manifestPlaceholders["library"] = "false" }
        create("netflix") { dimension = "app"; applicationId = "com.netflix.mediaclient"; manifestPlaceholders["label"] = "Netflix" }
        create("bstar") { dimension = "app"; applicationId = "com.bstar.intl"; manifestPlaceholders["label"] = "bilibili" }
        create("film") { dimension = "app"; applicationId = "test.filem"; manifestPlaceholders["label"] = "FilemUji" }
        create("play") { dimension = "app"; applicationId = "com.android.vending"; manifestPlaceholders["label"] = "PlayUji"; manifestPlaceholders["shop"] = "market"; manifestPlaceholders["library"] = "false" }
        create("gallery") { dimension = "app"; applicationId = "com.huawei.appmarket"; manifestPlaceholders["label"] = "GalleryUji"; manifestPlaceholders["shop"] = "appmarket"; manifestPlaceholders["library"] = "false" }
        create("iqiyi") { dimension = "app"; applicationId = "com.iqiyi.i18n"; manifestPlaceholders["label"] = "iQIYI" }
    }
}
