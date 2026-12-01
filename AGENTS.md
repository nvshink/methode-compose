# Project rules

- Use JDK 25 for Gradle and JVM development in this repository.
- Compile all JVM and Android targets to JVM 25 (`JvmTarget.JVM_25`).
- Keep parser dependencies isolated inside their format adapter modules; do not add parser dependencies to core or Compose modules.
