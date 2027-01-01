package dev.encopod

// Keep only symbols and line numbers. Exception messages, stack dumps, paths,
// device data and thread names can contain private information.
internal fun failureNote(error: Throwable): String {
    val causes = generateSequence(error) { it.cause }.take(6).toList()
    val symbols = Regex("[A-Za-z0-9_.$<>-]{1,160}")
    val location = causes.asReversed().asSequence()
        .flatMap { it.stackTrace.take(30).asSequence() }
        .filter { symbols.matches(it.className) && symbols.matches(it.methodName) }
        .distinctBy { it.className to it.methodName }
        .take(5)
        .map { it.className.substringAfterLast('.') + "." + it.methodName + ":" + it.lineNumber }
    return (sequenceOf(causes.last().javaClass.simpleName) + location).joinToString("\n").take(480)
}
