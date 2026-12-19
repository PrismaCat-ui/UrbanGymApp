import SwiftUI
import Foundation
import UIKit

struct AmountSheet: View {
    @EnvironmentObject private var store: AppStore
    @Environment(\.dismiss) private var dismiss
    let food: Food
    let dateKey: String
    let method: String
    let onSaved: () -> Void

    @State private var amountText = "100"
    @State private var meal: Meal

    init(food: Food, dateKey: String, defaultMeal: Meal, method: String, onSaved: @escaping () -> Void) {
        self.food = food
        self.dateKey = dateKey
        self.method = method
        self.onSaved = onSaved
        _meal = State(initialValue: defaultMeal)
    }

    private var amount: Double? {
        guard let value = parseNumber(amountText), value > 0, value <= 10_000 else { return nil }
        return value
    }

    var body: some View {
        NavigationStack {
            ScrollView {
                VStack(alignment: .leading, spacing: 12) {
                    UgCard {
                        VStack(alignment: .leading, spacing: 4) {
                            Text(food.name).font(.headline)
                            if !food.brand.isEmpty {
                                Text(food.brand).font(.caption).foregroundStyle(Color.ugMuted)
                            }
                            Text("На 100 \(food.unitLabel): \(formatKcal(food.kcal100)) ккал · Б \(formatGrams(food.protein100)) · Ж \(formatGrams(food.fat100)) · У \(formatGrams(food.carbs100))")
                                .font(.caption)
                                .foregroundStyle(Color.ugMuted)
                        }
                    }

                    UgCard {
                        VStack(alignment: .leading, spacing: 10) {
                            Text("Количество, \(food.unitLabel)")
                                .font(.subheadline.weight(.semibold))
                            TextField("100", text: $amountText)
                                .keyboardType(.decimalPad)
                                .font(.title3.weight(.semibold))
                                .padding(12)
                                .background(Color.ugCardElevated)
                                .clipShape(RoundedRectangle(cornerRadius: 12, style: .continuous))
                            HStack(spacing: 8) {
                                ForEach([50, 100, 150, 200], id: \.self) { preset in
                                    Button("\(preset)") {
                                        amountText = "\(preset)"
                                    }
                                    .font(.footnote.weight(.semibold))
                                    .buttonStyle(.bordered)
                                    .tint(.ugYellow)
                                }
                            }
                            Picker("Приём пищи", selection: $meal) {
                                ForEach(Meal.allCases) { item in
                                    Text(item.label).tag(item)
                                }
                            }
                            .pickerStyle(.segmented)

                            if let amount = amount {
                                let k = amount / 100.0
                                Text("\(formatKcal(food.kcal100 * k)) ккал")
                                    .font(.title3.weight(.bold))
                                    .foregroundStyle(Color.ugYellow)
                                Text("Б \(formatGrams(food.protein100 * k)) г · Ж \(formatGrams(food.fat100 * k)) г · У \(formatGrams(food.carbs100 * k)) г · Клетчатка \(formatGrams(food.fiber100 * k)) г")
                                    .font(.footnote)
                                    .foregroundStyle(Color.ugMuted)
                            } else {
                                Text("Введите количество от 0,1 до 10 000")
                                    .font(.caption)
                                    .foregroundStyle(Color.ugMuted)
                            }
                        }
                    }

                    Button {
                        guard let amount = amount else {
                            store.toastMessage("Введите количество от 0,1 до 10 000")
                            return
                        }
                        store.logFood(food: food, amount: amount, meal: meal, dateKey: dateKey, method: method)
                        store.toastMessage("Добавлено: \(food.name)")
                        onSaved()
                        dismiss()
                    } label: {
                        Text("Записать в дневник")
                            .font(.headline)
                            .frame(maxWidth: .infinity, minHeight: 50)
                    }
                    .buttonStyle(.borderedProminent)
                    .tint(.ugYellow)
                    .foregroundStyle(.black)
                    .disabled(amount == nil)
                }
                .padding(16)
            }
            .ugBackground()
            .navigationTitle("Порция")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) {
                    Button("Отмена") { dismiss() }.tint(.ugYellow)
                }
            }
        }
    }
}

struct FoodPickerScreen: View {
    @EnvironmentObject private var store: AppStore
    @Environment(\.dismiss) private var dismiss
    let dateKey: String
    let defaultMeal: Meal

    @State private var query = ""
    @State private var selectedFood: Food?
    @State private var showEditor = false
    @State private var savedInSheet = false

    private var filtered: [Food] {
        let q = query.trimmingCharacters(in: .whitespacesAndNewlines).lowercased()
        let list = store.data.foods
        guard !q.isEmpty else { return list }
        return list.filter { $0.name.lowercased().contains(q) || $0.brand.lowercased().contains(q) }
    }

    var body: some View {
        NavigationStack {
            ScrollView {
                VStack(spacing: 10) {
                    TextField("Поиск продукта", text: $query)
                        .padding(12)
                        .background(Color.ugCardElevated)
                        .clipShape(RoundedRectangle(cornerRadius: 12, style: .continuous))

                    Button {
                        showEditor = true
                    } label: {
                        Label("Создать продукт вручную", systemImage: "square.and.pencil")
                            .frame(maxWidth: .infinity, minHeight: 44)
                    }
                    .buttonStyle(.bordered)
                    .tint(.ugYellow)

                    ForEach(filtered) { food in
                        Button {
                            savedInSheet = false
                            selectedFood = food
                        } label: {
                            VStack(alignment: .leading, spacing: 3) {
                                Text(food.name)
                                    .font(.subheadline.weight(.semibold))
                                    .foregroundStyle(.white)
                                Text("\(formatKcal(food.kcal100)) ккал / 100 \(food.unitLabel) · Б \(formatGrams(food.protein100)) · Ж \(formatGrams(food.fat100)) · У \(formatGrams(food.carbs100))" + (food.brand.isEmpty ? "" : " · \(food.brand)"))
                                    .font(.caption)
                                    .foregroundStyle(Color.ugMuted)
                            }
                            .frame(maxWidth: .infinity, alignment: .leading)
                            .padding(12)
                            .background(Color.ugCard)
                            .clipShape(RoundedRectangle(cornerRadius: 14, style: .continuous))
                        }
                        .buttonStyle(.plain)
                    }
                }
                .padding(16)
            }
            .ugBackground()
            .navigationTitle("Выбор продукта")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) {
                    Button("Закрыть") { dismiss() }.tint(.ugYellow)
                }
            }
            .sheet(item: $selectedFood, onDismiss: {
                if savedInSheet { dismiss() }
            }) { food in
                AmountSheet(food: food, dateKey: dateKey, defaultMeal: defaultMeal, method: "food") {
                    savedInSheet = true
                }
                .environmentObject(store)
            }
            .sheet(isPresented: $showEditor) {
                FoodEditorSheet { _ in
                    store.toastMessage("Продукт сохранён")
                }
                .environmentObject(store)
            }
        }
    }
}

struct FoodEditorSheet: View {
    @EnvironmentObject private var store: AppStore
    @Environment(\.dismiss) private var dismiss
    let barcode: String?
    let onSaved: (Food) -> Void

    @State private var name = ""
    @State private var brand = ""
    @State private var kcal = ""
    @State private var protein = ""
    @State private var fat = ""
    @State private var carbs = ""
    @State private var fiber = ""
    @State private var isLiquid = false

    init(barcode: String? = nil, onSaved: @escaping (Food) -> Void) {
        self.barcode = barcode
        self.onSaved = onSaved
    }

    var body: some View {
        NavigationStack {
            ScrollView {
                VStack(alignment: .leading, spacing: 12) {
                    if let barcode = barcode {
                        Text("Штрихкод: \(barcode)")
                            .font(.footnote)
                            .foregroundStyle(Color.ugMuted)
                    }
                    UgCard {
                        VStack(alignment: .leading, spacing: 10) {
                            UgTextField(title: "Название", text: $name)
                            UgTextField(title: "Бренд (необязательно)", text: $brand)
                            UgTextField(title: "Калории на 100 г/мл", text: $kcal, keyboard: .decimalPad)
                            UgTextField(title: "Белки, г", text: $protein, keyboard: .decimalPad)
                            UgTextField(title: "Жиры, г", text: $fat, keyboard: .decimalPad)
                            UgTextField(title: "Углеводы, г", text: $carbs, keyboard: .decimalPad)
                            UgTextField(title: "Клетчатка, г (необязательно)", text: $fiber, keyboard: .decimalPad)
                            Toggle("Жидкость (на 100 мл)", isOn: $isLiquid)
                                .tint(.ugYellow)
                        }
                    }
                    Button {
                        save()
                    } label: {
                        Text("Сохранить продукт")
                            .font(.headline)
                            .frame(maxWidth: .infinity, minHeight: 48)
                    }
                    .buttonStyle(.borderedProminent)
                    .tint(.ugYellow)
                    .foregroundStyle(.black)
                }
                .padding(16)
            }
            .ugBackground()
            .navigationTitle(barcode == nil ? "Новый продукт" : "Этикетка товара")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) {
                    Button("Отмена") { dismiss() }.tint(.ugYellow)
                }
            }
        }
    }

    private func save() {
        let trimmedName = name.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !trimmedName.isEmpty else {
            store.toastMessage("Введите название продукта")
            return
        }
        guard let kcalValue = parseNumber(kcal), (0...10_000).contains(kcalValue) else {
            store.toastMessage("Укажите калории (0–10 000)")
            return
        }
        let p = parseNumber(protein) ?? 0
        let f = parseNumber(fat) ?? 0
        let c = parseNumber(carbs) ?? 0
        let fb = parseNumber(fiber) ?? 0
        guard p >= 0, f >= 0, c >= 0, fb >= 0 else {
            store.toastMessage("БЖУ не может быть отрицательным")
            return
        }
        let food = Food(
            barcode: barcode, name: trimmedName,
            brand: brand.trimmingCharacters(in: .whitespacesAndNewlines),
            kcal100: kcalValue, protein100: p, fat100: f, carbs100: c, fiber100: fb,
            isLiquid: isLiquid
        )
        let saved = store.addFood(food)
        onSaved(saved)
        dismiss()
    }
}
