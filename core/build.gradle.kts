plugins {
    alias(libs.plugins.kotlin.jvm)
}

kotlin {
    jvmToolchain(17)
}

dependencies {
    testImplementation(libs.junit)
}

tasks.test {
    // Paths to the read-only Chummer checkout and reference characters (see README, Building).
    val chummerSrc = providers.gradleProperty("chummer.src").orNull?.takeIf { it.isNotBlank() }
        ?: throw GradleException("Set chummer.src to a checkout of chummer5a (at the commit in chummer-pin.txt): put chummer.src=/path/to/chummer5a in ~/.gradle/gradle.properties, or pass -Pchummer.src=/path/to/chummer5a. See README, Building.")
    systemProperty("chummer.src", chummerSrc)
    // The private reference characters are optional: without them only the tests that need nothing but chummer.src run.
    val chummerReference = providers.gradleProperty("chummer.reference").orNull?.takeIf { it.isNotBlank() }
    systemProperty("chummer.reference", chummerReference ?: "")
    // Optional folder of characters from bug reports and testers, kept outside the repo (see Fixtures). Empty when not set.
    systemProperty("chummer.submitted", providers.gradleProperty("chummer.submitted").getOrElse(""))
    // Adding or changing a character there must rerun the tests, so the folder counts as an input.
    providers.gradleProperty("chummer.submitted").orNull?.takeIf { it.isNotBlank() }?.let { inputs.dir(it).optional() }
    // Set to true to add the open data set's bonus shapes to bonus-shapes.txt (see DataSetDriftTest).
    systemProperty("chummer.updateShapes", providers.gradleProperty("chummer.updateShapes").getOrElse("false"))
    testLogging { showStandardStreams = true }

    // -Pchummer.publicOnly=true runs only the tests that need nothing but the public chummer5a checkout (what CI can run).
    // A test class that names chummer.reference needs the private reference characters, so it is left out. Found by reading the sources,
    // so a new test is sorted without anyone keeping a list.
    if (providers.gradleProperty("chummer.publicOnly").orNull == "true" || chummerReference == null) {
        val root = file("src/test/kotlin")
        val needsReference = fileTree(root) { include("**/*.kt") }.files
            .filter { "chummer.reference" in it.readText() }
            .map { it.relativeTo(root).path.removeSuffix(".kt").replace(File.separatorChar, '.') }
        filter { needsReference.forEach { excludeTestsMatching(it) } }
    }
}
