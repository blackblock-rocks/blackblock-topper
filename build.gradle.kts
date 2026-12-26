plugins { java }
group = "rocks.blackblock"
version = "0.7.0-basalt"
val basaltDir = providers.gradleProperty("basaltDir").orElse("../../blackblock-basalt").get()
apply(from = file("$basaltDir/gradle/module.gradle.kts"))

dependencies {
    for (module in listOf("core", "belongings", "greenery", "cosmetics", "extra", "brilliance", "transport", "structure"))
        add("basaltModules", "rocks.blackblock:blackblock-$module")
}
// They are there for the world tests alone, which ask whether every item is in a catalogue: topper itself knows none of them.
configurations.compileOnly { setExtendsFrom(emptySet()) }

// The modules share the blackblock namespace, so the namespace alone would select their world tests too.
tasks.withType<JavaExec>().matching { it.name.startsWith("gameTest") }.configureEach {
    if (!providers.gradleProperty("gameTests").isPresent) args("--tests", "blackblock:topper_*")
}
