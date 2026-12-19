package com.example.gymlog.data.db

data class ExerciseSeed(val name: String, val muscleGroup: String, val equipment: String)

data class FoodSeed(
    val name: String,
    val brand: String = "",
    val barcode: String? = null,
    val kcal: Double,
    val protein: Double,
    val fat: Double,
    val carbs: Double,
    val fiber: Double = 0.0,
    val basis: String = "g",
    val density: Double? = null,
    val source: String = "custom"
)

data class PortionSeed(val foodName: String, val label: String, val grams: Double)

object SeedData {

    val exercises = listOf(
        ExerciseSeed("Жим лёжа", "Грудь", "Штанга"),
        ExerciseSeed("Приседания со штангой", "Ноги", "Штанга"),
        ExerciseSeed("Становая тяга", "Спина", "Штанга"),
        ExerciseSeed("Подтягивания", "Спина", "Свой вес"),
        ExerciseSeed("Жим стоя", "Плечи", "Штанга"),
        ExerciseSeed("Тяга штанги в наклоне", "Спина", "Штанга"),
        ExerciseSeed("Сгибание на бицепс", "Руки", "Гантели"),
        ExerciseSeed("Разгибание на трицепс", "Руки", "Блок")
    )

    val foods = listOf(
        FoodSeed("Творог 5% «Демо»", "Молочная ферма", "04601234567893", 121.0, 16.0, 5.0, 3.0, source = "label"),
        FoodSeed("Молоко 2.5% «Демо»", "Молочная ферма", "04601234567909", 52.0, 2.8, 2.5, 4.7, basis = "ml", density = 1.03, source = "label"),
        FoodSeed("Овсяные хлопья «Демо»", "Зерновой двор", "04601234567916", 352.0, 12.3, 6.2, 61.8, fiber = 8.0, source = "label"),
        FoodSeed("Куриная грудка «Демо» охлаждённая", "Ферма", "04601234567923", 165.0, 31.0, 3.6, 0.0, source = "label"),
        FoodSeed("Протеиновый батончик «Демо»", "SportBar", "04601234567930", 380.0, 30.0, 12.0, 38.0, fiber = 4.0, source = "label"),
        FoodSeed("Йогурт натуральный «Демо» 2.5%", "Молочная ферма", "04601234567947", 57.0, 3.3, 2.5, 4.0, source = "label"),
        FoodSeed("Сыр Российский «Демо» 45%", "Молочная ферма", "04601234567954", 364.0, 24.0, 30.0, 0.0, source = "label"),

        FoodSeed("Куриная грудка (сырая)", kcal = 165.0, protein = 31.0, fat = 3.6, carbs = 0.0),
        FoodSeed("Куриное бедро без кожи", kcal = 160.0, protein = 19.0, fat = 9.0, carbs = 0.0),
        FoodSeed("Говядина постная", kcal = 187.0, protein = 18.6, fat = 12.7, carbs = 0.0),
        FoodSeed("Индейка филе", kcal = 104.0, protein = 19.2, fat = 2.0, carbs = 0.0),
        FoodSeed("Минтай", kcal = 72.0, protein = 16.0, fat = 0.9, carbs = 0.0),
        FoodSeed("Лосось", kcal = 208.0, protein = 20.0, fat = 13.0, carbs = 0.0),
        FoodSeed("Тунец в собственном соку", kcal = 96.0, protein = 22.0, fat = 1.0, carbs = 0.0),
        FoodSeed("Яйцо куриное", kcal = 143.0, protein = 12.6, fat = 9.5, carbs = 0.7),
        FoodSeed("Яичный белок", kcal = 52.0, protein = 11.0, fat = 0.2, carbs = 0.0),
        FoodSeed("Творог 5%", kcal = 121.0, protein = 16.0, fat = 5.0, carbs = 3.0),
        FoodSeed("Творог 0%", kcal = 79.0, protein = 16.5, fat = 0.5, carbs = 1.5),
        FoodSeed("Творог 9%", kcal = 159.0, protein = 15.0, fat = 9.0, carbs = 3.0),
        FoodSeed("Молоко 2.5%", kcal = 52.0, protein = 2.8, fat = 2.5, carbs = 4.7, basis = "ml", density = 1.03),
        FoodSeed("Молоко 3.2%", kcal = 60.0, protein = 2.9, fat = 3.2, carbs = 4.7, basis = "ml", density = 1.03),
        FoodSeed("Кефир 2.5%", kcal = 50.0, protein = 2.9, fat = 2.5, carbs = 4.0, basis = "ml", density = 1.03),
        FoodSeed("Сметана 15%", kcal = 158.0, protein = 2.6, fat = 15.0, carbs = 3.6),
        FoodSeed("Сметана 20%", kcal = 206.0, protein = 2.5, fat = 20.0, carbs = 3.4),
        FoodSeed("Сыр твёрдый 45%", kcal = 364.0, protein = 24.0, fat = 30.0, carbs = 0.0),
        FoodSeed("Масло сливочное 82.5%", kcal = 748.0, protein = 0.5, fat = 82.5, carbs = 0.8),
        FoodSeed("Масло подсолнечное", kcal = 899.0, protein = 0.0, fat = 99.9, carbs = 0.0),
        FoodSeed("Масло оливковое", kcal = 898.0, protein = 0.0, fat = 99.8, carbs = 0.0),
        FoodSeed("Рис белый сухой", kcal = 344.0, protein = 6.7, fat = 0.7, carbs = 78.9),
        FoodSeed("Рис отварной", kcal = 116.0, protein = 2.2, fat = 0.5, carbs = 23.5),
        FoodSeed("Гречка сухая", kcal = 343.0, protein = 12.6, fat = 3.3, carbs = 62.0, fiber = 10.0),
        FoodSeed("Гречка отварная", kcal = 110.0, protein = 3.6, fat = 1.2, carbs = 21.0, fiber = 2.7),
        FoodSeed("Овсяные хлопья", kcal = 352.0, protein = 12.3, fat = 6.2, carbs = 61.8, fiber = 8.0),
        FoodSeed("Макароны сухие", kcal = 350.0, protein = 12.0, fat = 1.5, carbs = 70.0),
        FoodSeed("Макароны отварные", kcal = 131.0, protein = 5.0, fat = 1.1, carbs = 25.0),
        FoodSeed("Картофель", kcal = 77.0, protein = 2.0, fat = 0.4, carbs = 16.3, fiber = 1.5),
        FoodSeed("Батат", kcal = 86.0, protein = 1.6, fat = 0.1, carbs = 20.1, fiber = 3.0),
        FoodSeed("Хлеб белый", kcal = 265.0, protein = 7.7, fat = 3.2, carbs = 49.0, fiber = 2.7),
        FoodSeed("Хлеб ржаной", kcal = 210.0, protein = 6.8, fat = 1.3, carbs = 40.0, fiber = 5.8),
        FoodSeed("Огурец", kcal = 15.0, protein = 0.8, fat = 0.1, carbs = 2.8, fiber = 0.7),
        FoodSeed("Помидор", kcal = 20.0, protein = 1.1, fat = 0.2, carbs = 3.7, fiber = 1.2),
        FoodSeed("Капуста белокочанная", kcal = 28.0, protein = 1.8, fat = 0.1, carbs = 4.7, fiber = 2.0),
        FoodSeed("Морковь", kcal = 35.0, protein = 0.9, fat = 0.2, carbs = 7.2, fiber = 2.8),
        FoodSeed("Лук репчатый", kcal = 41.0, protein = 1.4, fat = 0.2, carbs = 8.2, fiber = 1.7),
        FoodSeed("Перец болгарский", kcal = 27.0, protein = 1.3, fat = 0.1, carbs = 5.3, fiber = 1.7),
        FoodSeed("Брокколи", kcal = 34.0, protein = 2.8, fat = 0.4, carbs = 6.6, fiber = 2.6),
        FoodSeed("Яблоко", kcal = 52.0, protein = 0.4, fat = 0.2, carbs = 9.8, fiber = 2.4),
        FoodSeed("Банан", kcal = 96.0, protein = 1.5, fat = 0.2, carbs = 21.8, fiber = 2.6),
        FoodSeed("Апельсин", kcal = 47.0, protein = 0.9, fat = 0.1, carbs = 11.8, fiber = 2.4),
        FoodSeed("Груша", kcal = 57.0, protein = 0.4, fat = 0.3, carbs = 15.2, fiber = 3.1),
        FoodSeed("Виноград", kcal = 69.0, protein = 0.6, fat = 0.2, carbs = 17.0, fiber = 0.9),
        FoodSeed("Фасоль отварная", kcal = 123.0, protein = 8.7, fat = 0.5, carbs = 21.5, fiber = 6.4),
        FoodSeed("Чечевица отварная", kcal = 116.0, protein = 9.0, fat = 0.4, carbs = 20.1, fiber = 7.9),
        FoodSeed("Нут отварной", kcal = 164.0, protein = 8.9, fat = 2.6, carbs = 27.4, fiber = 7.6),
        FoodSeed("Грецкий орех", kcal = 654.0, protein = 15.2, fat = 65.2, carbs = 13.7, fiber = 6.7),
        FoodSeed("Миндаль", kcal = 579.0, protein = 21.2, fat = 49.9, carbs = 21.6, fiber = 12.5),
        FoodSeed("Арахис", kcal = 567.0, protein = 26.3, fat = 49.2, carbs = 16.1, fiber = 8.5),
        FoodSeed("Мёд", kcal = 304.0, protein = 0.3, fat = 0.0, carbs = 82.4),
        FoodSeed("Сахар", kcal = 400.0, protein = 0.0, fat = 0.0, carbs = 100.0),
        FoodSeed("Шоколад тёмный 70%", kcal = 598.0, protein = 7.9, fat = 42.6, carbs = 45.9, fiber = 10.9),
        FoodSeed("Кола", kcal = 42.0, protein = 0.0, fat = 0.0, carbs = 10.6, basis = "ml", density = 1.04),
        FoodSeed("Сок апельсиновый", kcal = 45.0, protein = 0.7, fat = 0.2, carbs = 10.4, basis = "ml", density = 1.05),
        FoodSeed("Вода питьевая", kcal = 0.0, protein = 0.0, fat = 0.0, carbs = 0.0, basis = "ml", density = 1.0)
    )

    val portions = listOf(
        PortionSeed("Яйцо куриное", "1 яйцо", 55.0),
        PortionSeed("Творог 5%", "1 порция", 150.0),
        PortionSeed("Молоко 2.5%", "1 стакан", 200.0),
        PortionSeed("Кефир 2.5%", "1 стакан", 200.0),
        PortionSeed("Овсяные хлопья", "1 порция", 60.0),
        PortionSeed("Гречка сухая", "1 порция", 80.0),
        PortionSeed("Рис белый сухой", "1 порция", 80.0),
        PortionSeed("Макароны сухие", "1 порция", 100.0),
        PortionSeed("Куриная грудка (сырая)", "1 порция", 200.0),
        PortionSeed("Банан", "1 средний банан", 120.0),
        PortionSeed("Яблоко", "1 среднее яблоко", 180.0),
        PortionSeed("Хлеб белый", "1 ломтик", 30.0),
        PortionSeed("Хлеб ржаной", "1 ломтик", 30.0),
        PortionSeed("Молоко 2.5% «Демо»", "1 стакан (200 мл)", 200.0)
    )
}
