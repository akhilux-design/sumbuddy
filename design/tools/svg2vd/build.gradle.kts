plugins {
    java
    application
}

java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}

dependencies {
    // Google's own SVG to VectorDrawable converter (the one behind Android Studio's "Vector Asset" import).
    implementation("com.android.tools:sdk-common:32.5.1")
}

application {
    mainClass.set("Svg2Vd")
}

// Defaults convert every icon of the project. Override with -PsvgDir=... -PoutDir=... if needed.
// With -Pbrand it converts the logo files of design/brand instead (launcher foreground and monochrome, notification).
val projectRoot = layout.projectDirectory.dir("../../..")
val svgDir = (findProperty("svgDir") as String?) ?: projectRoot.dir("design/icons/svg").asFile.path
val brandDir = projectRoot.dir("design/brand").asFile.path
val outDir = (findProperty("outDir") as String?) ?: projectRoot.dir("app/src/main/res/drawable").asFile.path
val brand = hasProperty("brand")

tasks.named<JavaExec>("run") {
    if (brand) args("--brand", brandDir, outDir) else args(svgDir, outDir)
}
