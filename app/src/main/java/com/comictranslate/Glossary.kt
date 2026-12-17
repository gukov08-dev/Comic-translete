package com.comictranslate

object Glossary {
    // Словарь терминов Limbus Company (EN → RU)
    private val terms = mapOf(
        "Sinner" to "Грешник",
        "Sinners" to "Грешники",
        "Manager" to "Управляющий",
        "Executive Manager" to "Исполнительный Управляющий",
        "E.G.O" to "E.G.O",
        "EGO" to "E.G.O",
        "Ishmael" to "Измаил",
        "Don Quixote" to "Дон Кихот",
        "Faust" to "Фауст",
        "Ryoshu" to "Рёсю",
        "Heathcliff" to "Хитклифф",
        "Hong Lu" to "Хон Лу",
        "Outis" to "Одиссей",
        "Gregor" to "Грегор",
        "Vergilius" to "Вергилий",
        "Charon" to "Харон",
        "Mephistopheles" to "Мефистофель",
        "Limbus Company" to "Limbus Company",
        "Distortion" to "Искажение",
        "Distorted" to "Искажённый",
        "Wing" to "Крыло",
        "The City" to "Город",
        "Backstreets" to "Задворки",
        "Nest" to "Гнездо",
        "Fixer" to "Фиксер",
        "Syndicate" to "Синдикат",
        "Peccatulum" to "Пеккатула",
        "Abnormality" to "Аномалия",
        "Abnormalities" to "Аномалии",
        "Enkephalin" to "Энцефалин",
        "Lobotomy" to "Лоботомия",
        "Lobotomy Corp" to "Lobotomy Corp",
        "Head" to "Голова",
        "Eye" to "Глаз",
        "Claw" to "Коготь",
        "Light" to "Свет",
        "Dark" to "Тьма",
        "Human" to "Человек",
        "Identity" to "Личность",
        "Identities" to "Личности",
        "Clash" to "Столкновение",
        "Stagger" to "Оглушение",
        "Sanity" to "Рассудок",
        "HP" to "HP",
        "SP" to "SP"
    )

    // Заменяем термины в исходном английском тексте до перевода
    fun applyPre(text: String): String {
        var result = text
        for ((en, ru) in terms) {
            result = result.replace(Regex("\\b${Regex.escape(en)}\\b"), ru)
        }
        return result
    }

    // Постобработка (если ML Kit всё же выдал английское слово)
    fun applyPost(text: String): String {
        var result = text
        for ((en, ru) in terms) {
            result = result.replace(Regex("(?i)\\b${Regex.escape(en)}\\b"), ru)
        }
        return result
    }
}
