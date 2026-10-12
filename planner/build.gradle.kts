plugins { java }
java { toolchain.languageVersion.set(JavaLanguageVersion.of(17)) }
val contracts by tasks.registering(JavaExec::class) {
    dependsOn(tasks.testClasses)
    classpath = sourceSets.test.get().runtimeClasspath
    mainClass.set("com.bettercontent.abyssal.planning.PlannerContracts")
}
tasks.check { dependsOn(contracts) }
