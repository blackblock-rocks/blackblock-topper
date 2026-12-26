plugins {
    id("org.gradle.toolchains.foojay-resolver-convention") version "1.0.0"
}
rootProject.name = "blackblock-topper"
val basaltDir = providers.gradleProperty("basaltDir").orElse("../../blackblock-basalt").get()
includeBuild(basaltDir) { name = "blackblock-basalt" }
// The world tests run with every module there is. Their own builds find the engine and each other by the same properties, so
// -PbasaltDir, -PcoreDir and the others take absolute paths.
for (module in listOf("core", "belongings", "greenery", "cosmetics", "extra", "brilliance", "transport", "structure"))
    includeBuild(providers.gradleProperty("${module}Dir").orElse("../blackblock-$module").get()) { name = "blackblock-$module" }
