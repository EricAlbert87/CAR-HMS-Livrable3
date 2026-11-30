# Vérification partielle — Livrable 3

- Le code Kotlin des couches `domain` et `application` a été compilé par `kotlinc 1.9.0` dans l’environnement de génération, avec annotations Spring `@Service` et `@Transactional` de substitution (pas de dépendances Spring présentes).
- Les 11 fichiers Gherkin ont été analysés par un petit banc d’essai Kotlin autonome; les 30 scénarios et leurs 124 étapes ont été évalués avec les classes `World.kt` et `Steps.kt` existantes : **30/30 réussis**.
- Cette vérification n’est **pas** une exécution officielle Cucumber/JUnit. L’exécution de `./gradlew clean test` reste nécessaire.
- L’exécution Docker, le chargement réel PostgreSQL, les appels CCN/Open-Meteo et la compilation Angular n’ont pas pu être vérifiés : Docker et les téléchargements des dépendances étaient indisponibles.
- L’équipe doit conserver des captures authentiques des vérifications Docker, Gradle et UI réalisées sur son ordinateur.
