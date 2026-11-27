group = "to.volpa.youtubetldw"

patches {
    about {
        name = "YouTube TL;DW Patches"
        description = "ReVanced patch for TizenTube Cobalt to add a 'Summarize (TL;DW)' long-press menu action."
        source = "https://github.com/NiltonVolpato/youtube-tldw"
        author = "NiltonVolpato"
        contact = "https://github.com/NiltonVolpato/youtube-tldw"
        website = "https://youtube-tldw.volpa.to"
        license = "MIT"
    }
}

dependencies {
    implementation(libs.guava)
    testImplementation(kotlin("test"))
    testImplementation(libs.junit.jupiter)
    testRuntimeOnly(libs.junit.platform.launcher)
}

tasks.withType<Test> {
    useJUnitPlatform()
}
