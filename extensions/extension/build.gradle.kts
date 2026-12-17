extension {
    name = "extensions/extension.mpe"
}

repositories {
    google()
    mavenCentral()
}

dependencies {
    implementation("dev.rikka.shizuku:api:13.1.5")
    implementation("dev.rikka.shizuku:provider:13.1.5")
}

android {
    namespace = "app.template.extension"

    defaultConfig {
        minSdk = 24
    }
}

dependencies {
    implementation("androidx.annotation:annotation:1.7.1")
}
