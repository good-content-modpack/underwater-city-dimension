plugins { java }
java { toolchain.languageVersion.set(JavaLanguageVersion.of(17)) }
val contracts by tasks.registering(JavaExec::class) {
    dependsOn(tasks.testClasses)
    classpath = sourceSets.test.get().runtimeClasspath
    mainClass.set("com.bettercontent.abyssal.planning.PlannerContracts")
}
val metropolisContracts by tasks.registering(JavaExec::class) {
    dependsOn(tasks.testClasses)
    classpath = sourceSets.test.get().runtimeClasspath
    mainClass.set("com.bettercontent.abyssal.planning.MetropolisContracts")
    maxHeapSize = "1g"
}
val fluidInterfaceContracts by tasks.registering(JavaExec::class) {
    dependsOn(tasks.testClasses)
    classpath=sourceSets.test.get().runtimeClasspath
    mainClass.set("com.bettercontent.abyssal.planning.FluidInterfaceContracts")
    maxHeapSize="256m"
}
val hullContracts by tasks.registering(JavaExec::class) {
    dependsOn(tasks.testClasses)
    classpath=sourceSets.test.get().runtimeClasspath
    mainClass.set("com.bettercontent.abyssal.planning.HullContracts")
    maxHeapSize="512m"
}
val metropolisJourneyContracts by tasks.registering(JavaExec::class) {
    dependsOn(tasks.testClasses)
    classpath=sourceSets.test.get().runtimeClasspath
    mainClass.set("com.bettercontent.abyssal.planning.MetropolisJourneyContracts")
    maxHeapSize="256m"
}
val metropolisSupportContracts by tasks.registering(JavaExec::class) {
    dependsOn(tasks.testClasses)
    classpath=sourceSets.test.get().runtimeClasspath
    mainClass.set("com.bettercontent.abyssal.planning.MetropolisSupportContracts")
    maxHeapSize="512m"
    jvmArgs("-XX:ActiveProcessorCount=2")
}
tasks.check { dependsOn(contracts, metropolisContracts, fluidInterfaceContracts, hullContracts, metropolisJourneyContracts, metropolisSupportContracts) }
