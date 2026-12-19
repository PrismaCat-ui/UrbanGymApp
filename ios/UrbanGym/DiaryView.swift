import SwiftUI
import Foundation

struct ScanRequest: Identifiable {
    let id = UUID()
    let dateKey: String
    let defaultMeal: Meal
}

struct PickFoodRequest: Identifiable {
    let id = UUID()
    let dateKey: String
    let defaultMeal: Meal
}

private func methodLabel(_ method: String) -> String {
    switch method {
    case "barcode": return "штрихкод / QR"
    case "quick": return "быстрая оценка"
    default: return "продукт"
    }
}

struct DiaryView: View {
    @EnvironmentObject private var store: AppStore
    @EnvironmentObject private var health: HealthStepsManager
    @Environment(\.scenePhase) private var scenePhase
    let goProfile: () -> Void

    @State private var selectedDate: Date = Date()
    @State private var stepsEditing = false
    @State private var stepsText = ""
    @State private var scanRequest: ScanRequest?
    @State private var pickFoodRequest: PickFoodRequest?

    private var dateKey: String { DateKey.string(from: selectedDate) }
    private var isToday: Bool { Calendar.current.isDateInToday(selectedDate) }
    private var healthTaskKey: String { dateKey + (store.profile == nil ? ":no-profile" : ":profile") }

    var body: some View {
        NavigationStack {
            ScrollView {
                VStack(alignment: .leading, spacing: 12) {
                    header
                    dateCard
                    if store.profile == nil {
                        profilePrompt
                    }
                    totalsCard
                    stepsCard
                    actionRow
                    mealsSection
                }
                .padding(.horizontal, 16)
                .padding(.top, 8)
                .padding(.bottom, 28)
            }
            .ugBackground()
            .scrollDismissesKeyboard(.interactively)
            .toolbar(.hidden, for: .navigationBar)
            .refreshable {
                await refreshFromHealth(explicit: false)
            }
            .task(id: healthTaskKey) {
                await refreshFromHealth(explicit: false)
            }
            .onChange(of: scenePhase) { _, phase in
                if phase == .active, isToday {
                    Task { await refreshFromHealth(explicit: false) }
                }
            }
            .sheet(item: $scanRequest) { request in
                ScannerScreen(dateKey: request.dateKey, defaultMeal: request.defaultMeal)
                    .environmentObject(store)
                    .environmentObject(health)
            }
            .sheet(item: $pickFoodRequest) { request in
                FoodPickerScreen(dateKey: request.dateKey, defaultMeal: request.defaultMeal)
                    .environmentObject(store)
            }
        }
    }

    @MainActor
    private func refreshFromHealth(explicit: Bool) async {
        guard isToday else { return }
        if !explicit, store.profile == nil { return }
        guard health.isAvailable else {
            if explicit { store.toastMessage("HealthKit недоступен на этом устройстве — введите шаги вручную") }
            return
        }
        if let steps = await health.fetchTodaySteps() {
            let hasHealthData = store.steps(for: dateKey)?.source == "health"
            if explicit || steps > 0 || hasHealthData {
                store.applyHealthSteps(steps, dateKey: dateKey, explicit: explicit)
            }
            if explicit { store.toastMessage("Шаги из Apple Health: \(steps)") }
        } else if explicit {
            store.toastMessage("Нет доступа к Apple Health — введите шаги вручную")
        }
    }

    private var header: some View {
        VStack(alignment: .leading, spacing: 2) {
            Text("Дневник питания")
                .font(.largeTitle.weight(.bold))
            Text("Граммы, калории, БЖУ и поиск по коду")
                .font(.caption)
                .foregroundStyle(Color.ugMuted)
        }
        .padding(.top, 4)
    }

    private var dateCard: some View {
        UgCard {
            HStack(spacing: 6) {
                Button {
                    shiftDate(-1)
                } label: {
                    Image(systemName: "chevron.left")
                        .font(.headline.weight(.semibold))
                        .frame(width: 40, height: 40)
                }
                .tint(.white)
                Spacer()
                VStack(spacing: 2) {
                    Text(formatDate(selectedDate)).font(.headline)
                    Text(isToday ? "Сегодня" : weekdayLabel(selectedDate))
                        .font(.caption)
                        .foregroundStyle(Color.ugMuted)
                }
                Spacer()
                if !isToday {
                    Button("Сегодня") {
                        selectedDate = Date()
                        stepsEditing = false
                    }
                    .font(.footnote.weight(.semibold))
                    .tint(.ugYellow)
                }
                Button {
                    shiftDate(1)
                } label: {
                    Image(systemName: "chevron.right")
                        .font(.headline.weight(.semibold))
                        .frame(width: 40, height: 40)
                }
                .tint(.white)
            }
        }
    }

    private func shiftDate(_ days: Int) {
        if let date = Calendar.current.date(byAdding: .day, value: days, to: selectedDate) {
            selectedDate = date
        }
        stepsEditing = false
    }

    private var profilePrompt: some View {
        UgCard {
            VStack(alignment: .leading, spacing: 8) {
                Text("Профиль не заполнен").font(.headline)
                Text("Заполните пол, дату рождения, рост, текущий вес и цель — тогда приложение посчитает расход калорий и БЖУ.")
                    .font(.caption)
                    .foregroundStyle(Color.ugMuted)
                Button("Заполнить профиль", action: goProfile)
                    .buttonStyle(.borderedProminent)
                    .tint(.ugYellow)
                    .foregroundStyle(.black)
            }
        }
    }

    private var totalsCard: some View {
        let totals = store.dayTotals(for: dateKey)
        let daily = store.dailyEnergy(for: dateKey)
        return UgCard {
            VStack(alignment: .leading, spacing: 8) {
                Text("Итого за день")
                    .font(.caption)
                    .foregroundStyle(Color.ugMuted)
                if let daily = daily, let target = daily.targetKcal,
                   let targetMin = daily.targetMinKcal, let targetMax = daily.targetMaxKcal {
                    Text("\(formatKcal(totals.kcal)) / \(formatKcalRange(targetMin, targetMax)) ккал")
                        .font(.title2.weight(.bold))
                    Text("Цель — диапазон; прогресс и «осталось» считаются по середине")
                        .font(.caption)
                        .foregroundStyle(Color.ugMuted)
                    GeometryReader { geo in
                        ZStack(alignment: .leading) {
                            Capsule().fill(Color.ugTrack)
                            Capsule().fill(Color.ugYellow)
                                .frame(width: max(4, geo.size.width * CGFloat(min(max(totals.kcal / target, 0), 1))))
                        }
                    }
                    .frame(height: 8)
                    let left = target - totals.kcal
                    Text(left >= 0 ? "Осталось: \(formatKcal(left)) ккал" : "Превышение: \(formatKcal(-left)) ккал")
                        .font(.caption)
                        .foregroundStyle(Color.ugMuted)
                    macroRows(totals: totals, daily: daily)
                    if let bmr = daily.bmrKcal, let burnMin = daily.burnMinKcal, let burnMax = daily.burnMaxKcal {
                        Text("Расход: \(formatKcalRange(burnMin, burnMax)) ккал = BMR \(formatKcal(bmr)) + шаги \(formatKcal(daily.stepsKcal)) + тренировки \(formatKcal(daily.workoutsKcal)) (БЖУ — ориентир, граммы показаны диапазоном)")
                            .font(.caption)
                            .foregroundStyle(Color.white.opacity(0.9))
                    }
                } else {
                    Text("\(formatKcal(totals.kcal)) ккал")
                        .font(.title2.weight(.bold))
                    Text("Б \(formatGrams(totals.proteinG)) · Ж \(formatGrams(totals.fatG)) · У \(formatGrams(totals.carbsG)) г")
                        .font(.footnote)
                        .foregroundStyle(Color.ugMuted)
                    if let profile = store.profile {
                        Text(missingDailyHint(profile: profile, daily: daily))
                            .font(.caption)
                            .foregroundStyle(Color.ugMuted)
                    }
                }
            }
        }
    }

    private func missingDailyHint(profile: UserProfile, daily: DailyEnergy?) -> String {
        if profile.weightKg == nil && store.effectiveWeightKg == nil {
            return "Укажите текущий вес в профиле, чтобы рассчитать расход и цель по калориям."
        }
        if daily?.bmrKcal == nil {
            return "BMR и цель по калориям считаются для возраста 18–100 лет."
        }
        return "Добавьте замер веса в разделе «Прогресс» или укажите вес в профиле."
    }

    @ViewBuilder
    private func macroRows(totals: DayTotals, daily: DailyEnergy) -> some View {
        let macro = daily.macroRange
        MacroProgressRow(
            title: "Белки", consumed: totals.proteinG,
            minG: macro?.proteinMinG ?? daily.proteinTargetG ?? 0,
            maxG: macro?.proteinMaxG ?? daily.proteinTargetG ?? 0,
            targetG: daily.proteinTargetG ?? 0, unit: "г"
        )
        MacroProgressRow(
            title: "Жиры", consumed: totals.fatG,
            minG: macro?.fatMinG ?? daily.fatTargetG ?? 0,
            maxG: macro?.fatMaxG ?? daily.fatTargetG ?? 0,
            targetG: daily.fatTargetG ?? 0, unit: "г"
        )
        MacroProgressRow(
            title: "Углеводы", consumed: totals.carbsG,
            minG: macro?.carbsMinG ?? daily.carbsTargetG ?? 0,
            maxG: macro?.carbsMaxG ?? daily.carbsTargetG ?? 0,
            targetG: daily.carbsTargetG ?? 0, unit: "г"
        )
        MacroProgressRow(
            title: "Клетчатка", consumed: totals.fiberG,
            minG: macro?.fiberMinG ?? daily.fiberTargetG ?? 0,
            maxG: macro?.fiberMaxG ?? daily.fiberTargetG ?? 0,
            targetG: daily.fiberTargetG ?? 0, unit: "г"
        )
    }

    private var stepsCard: some View {
        let stepsDay = store.steps(for: dateKey)
        let steps = stepsDay?.steps ?? 0
        let source = stepsDay?.source ?? ""
        let daily = store.dailyEnergy(for: dateKey)
        let sourceLabel: String
        switch source {
        case "health": sourceLabel = "Apple Health"
        case "manual": sourceLabel = "введено вручную"
        default: sourceLabel = "нет данных"
        }
        return UgCard {
            VStack(alignment: .leading, spacing: 8) {
                HStack(alignment: .top) {
                    VStack(alignment: .leading, spacing: 2) {
                        Text(isToday ? "Шаги за сегодня" : "Шаги за \(formatDate(selectedDate))")
                            .font(.subheadline.weight(.semibold))
                        Text("\(steps) шагов" + (daily != nil ? " · +\(formatKcal(daily?.stepsKcal ?? 0)) ккал" : ""))
                            .font(.title3.weight(.bold))
                        Text(sourceLabel)
                            .font(.caption)
                            .foregroundStyle(Color.ugMuted)
                    }
                    Spacer()
                    if !stepsEditing {
                        Button(source.isEmpty ? "Ввести шаги" : "Изменить") {
                            stepsText = "\(steps)"
                            stepsEditing = true
                        }
                        .font(.subheadline.weight(.semibold))
                        .tint(.ugYellow)
                    }
                }

                if stepsEditing {
                    TextField("Шаги за день (0–100 000)", text: $stepsText)
                        .keyboardType(.numberPad)
                        .padding(10)
                        .background(Color.ugCardElevated)
                        .clipShape(RoundedRectangle(cornerRadius: 12, style: .continuous))
                    Text("≈0,45 ккал на 1 кг веса за 1000 шагов сверх BMR")
                        .font(.caption)
                        .foregroundStyle(Color.ugMuted)
                    HStack(spacing: 10) {
                        Button("Сохранить шаги") {
                            let digits = Gtin.digits(stepsText)
                            if let value = Int(digits), (0...100_000).contains(value) {
                                store.saveManualSteps(dateKey: dateKey, steps: value)
                                stepsEditing = false
                                store.toastMessage("Шаги сохранены")
                            } else {
                                store.toastMessage("Шаги: целое число от 0 до 100 000")
                            }
                        }
                        .buttonStyle(.borderedProminent)
                        .tint(.ugYellow)
                        .foregroundStyle(.black)
                        Button("Отмена") {
                            stepsEditing = false
                        }
                        .buttonStyle(.bordered)
                        .tint(.ugMuted)
                    }
                }

                if isToday && !stepsEditing {
                    if health.isAvailable {
                        Button {
                            Task { await refreshFromHealth(explicit: true) }
                        } label: {
                            if health.isBusy {
                                HStack(spacing: 6) {
                                    ProgressView().tint(.ugYellow)
                                    Text("Читаю Apple Health…")
                                }
                            } else {
                                Text("Обновить из Health")
                            }
                        }
                        .buttonStyle(.bordered)
                        .tint(.ugYellow)
                        .disabled(health.isBusy)
                        Text("Пока приложение открыто, шаги за сегодня подтягиваются из Apple Health. Если Health недоступен — введите шаги вручную.")
                            .font(.caption)
                            .foregroundStyle(Color.ugMuted)
                    } else {
                        Text("HealthKit недоступен на этом устройстве — введите шаги вручную.")
                            .font(.caption)
                            .foregroundStyle(Color.ugMuted)
                    }
                }
            }
        }
    }

    private var actionRow: some View {
        HStack(spacing: 10) {
            Button {
                scanRequest = ScanRequest(dateKey: dateKey, defaultMeal: Meal.forNow())
            } label: {
                Label("Сканировать", systemImage: "qrcode.viewfinder")
                    .font(.subheadline.weight(.semibold))
                    .frame(maxWidth: .infinity, minHeight: 46)
            }
            .buttonStyle(.borderedProminent)
            .tint(.ugYellow)
            .foregroundStyle(.black)

            Button {
                pickFoodRequest = PickFoodRequest(dateKey: dateKey, defaultMeal: Meal.forNow())
            } label: {
                Label("Продукт", systemImage: "plus")
                    .font(.subheadline.weight(.semibold))
                    .frame(maxWidth: .infinity, minHeight: 46)
            }
            .buttonStyle(.bordered)
            .tint(.ugYellow)
        }
    }

    @ViewBuilder
    private var mealsSection: some View {
        ForEach(Meal.allCases) { meal in
            let items = store.entries(for: dateKey, meal: meal)
            let mealKcal = items.reduce(0.0) { $0 + $1.kcal }
            UgCard {
                VStack(alignment: .leading, spacing: 8) {
                    HStack {
                        Text(meal.label).font(.headline)
                        Spacer()
                        Text("\(formatKcal(mealKcal)) ккал")
                            .font(.subheadline)
                            .foregroundStyle(Color.ugMuted)
                    }
                    if items.isEmpty {
                        Text("Нет записей")
                            .font(.caption)
                            .foregroundStyle(Color.ugMuted)
                    } else {
                        ForEach(items) { entry in
                            HStack(alignment: .top, spacing: 8) {
                                VStack(alignment: .leading, spacing: 2) {
                                    Text(entry.name).font(.subheadline.weight(.medium))
                                    Text("\(formatAmount(entry.amount)) г · \(formatKcal(entry.kcal)) ккал · Б \(formatGrams(entry.proteinG)) · Ж \(formatGrams(entry.fatG)) · У \(formatGrams(entry.carbsG))")
                                        .font(.caption)
                                        .foregroundStyle(Color.ugMuted)
                                    Text(methodLabel(entry.method))
                                        .font(.caption2)
                                        .foregroundStyle(Color.ugMuted.opacity(0.8))
                                }
                                Spacer()
                                Button(role: .destructive) {
                                    store.deleteEntry(entry.id)
                                    store.toastMessage("Запись удалена")
                                } label: {
                                    Image(systemName: "trash").font(.footnote)
                                }
                                .tint(.ugMuted)
                            }
                            if entry.id != items.last?.id {
                                Divider().overlay(Color.ugCardElevated)
                            }
                        }
                    }
                }
            }
        }
    }
}
