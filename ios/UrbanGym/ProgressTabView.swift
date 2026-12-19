import SwiftUI
import Foundation

struct ProgressTabView: View {
    @EnvironmentObject private var store: AppStore
    let goProfile: () -> Void

    @State private var showAddMeasurement = false

    private var todayKey: String { DateKey.today() }

    var body: some View {
        NavigationStack {
            ScrollView {
                VStack(alignment: .leading, spacing: 12) {
                    header
                    if store.profile == nil {
                        emptyProfile
                    } else {
                        if let latest = store.latestMeasurement {
                            metricsSection(latest: latest)
                        } else {
                            UgCard {
                                Text("Замеров тела пока нет. Добавьте вес и процент жира с аппарата — появятся ИМТ, состав тела, BMR и цель по БЖУ.")
                                    .font(.footnote)
                                    .foregroundStyle(Color.ugMuted)
                            }
                        }
                        Button {
                            showAddMeasurement = true
                        } label: {
                            Label("Добавить замер", systemImage: "plus")
                                .font(.subheadline.weight(.semibold))
                                .frame(maxWidth: .infinity, minHeight: 46)
                        }
                        .buttonStyle(.borderedProminent)
                        .tint(.ugYellow)
                        .foregroundStyle(.black)

                        energyCard
                        weeklyWorkoutsCard
                        measurementsHistory
                    }
                }
                .padding(.horizontal, 16)
                .padding(.top, 8)
                .padding(.bottom, 28)
            }
            .ugBackground()
            .toolbar(.hidden, for: .navigationBar)
            .sheet(isPresented: $showAddMeasurement) {
                AddMeasurementSheet()
                    .environmentObject(store)
            }
        }
    }

    private var header: some View {
        VStack(alignment: .leading, spacing: 2) {
            Text("Прогресс")
                .font(.largeTitle.weight(.bold))
            Text("Состав тела, энергия и тренировки")
                .font(.caption)
                .foregroundStyle(Color.ugMuted)
        }
        .padding(.top, 4)
    }

    private var emptyProfile: some View {
        UgCard {
            VStack(alignment: .leading, spacing: 8) {
                Text("Профиль не заполнен").font(.headline)
                Text("Без пола, даты рождения, роста и веса формулы не считаются.")
                    .font(.caption)
                    .foregroundStyle(Color.ugMuted)
                Button("Заполнить профиль", action: goProfile)
                    .buttonStyle(.borderedProminent)
                    .tint(.ugYellow)
                    .foregroundStyle(.black)
            }
        }
    }

    @ViewBuilder
    private func metricsSection(latest: BodyMeasurement) -> some View {
        let profile = store.profile
        let heightM = max(0.5, (profile?.heightCm ?? 175) / 100.0)
        let bmi = latest.weightKg / (heightM * heightM)
        let healthy = HealthCalc.healthyRange(heightCm: profile?.heightCm ?? 175)
        let targetZone: String? = profile?.targetWeightKg.map { target in
            if target < healthy.min { return "ниже здорового диапазона" }
            if target > healthy.max { return "выше здорового диапазона" }
            return "в пределах здорового диапазона"
        }

        HStack(spacing: 10) {
            metricCard("Вес", "\(formatGrams(latest.weightKg)) кг", subtitle: formatDate(latest.date))
            metricCard("ИМТ", String(format: "%.1f", bmi), subtitle: HealthCalc.bmiCategory(bmi))
        }

        HStack(spacing: 10) {
            let fatMass = latest.bodyFatPct.map { latest.weightKg * $0 / 100.0 }
            let leanMass = fatMass.map { latest.weightKg - $0 }
            let ffmi = leanMass.map { $0 / (heightM * heightM) }
            metricCard(
                "Процент жира",
                latest.bodyFatPct.map { "\(formatGrams($0)) %" } ?? "—",
                subtitle: fatMass.map { "масса жира \(formatGrams($0)) кг" } ?? "введите % жира с аппарата"
            )
            metricCard(
                "Сухая масса",
                leanMass.map { "\(formatGrams($0)) кг" } ?? "—",
                subtitle: ffmi.map { "FFMI \(String(format: "%.1f", $0))" } ?? "нужен % жира"
            )
        }

        UgCard {
            VStack(alignment: .leading, spacing: 4) {
                Text("Здоровый диапазон веса")
                    .font(.caption)
                    .foregroundStyle(Color.ugMuted)
                Text("\(formatGrams(healthy.min))–\(formatGrams(healthy.max)) кг")
                    .font(.title3.weight(.semibold))
                Text("по ИМТ 18,5–24,9 при росте \(formatGrams(profile?.heightCm ?? 175)) см")
                    .font(.caption)
                    .foregroundStyle(Color.ugMuted)
                if let target = profile?.targetWeightKg, let zone = targetZone {
                    Text("Цель по весу: \(formatGrams(target)) кг — \(zone)")
                        .font(.caption)
                        .padding(.top, 2)
                }
                if let waist = latest.waistCm {
                    Text("WHtR (талия / рост): \(String(format: "%.2f", waist / (profile?.heightCm ?? 175))) · ориентир < 0,5")
                        .font(.caption)
                        .padding(.top, 2)
                }
            }
        }
    }

    private func metricCard(_ title: String, _ value: String, subtitle: String) -> some View {
        UgCard {
            VStack(alignment: .leading, spacing: 3) {
                Text(title).font(.caption).foregroundStyle(Color.ugMuted)
                Text(value).font(.title3.weight(.bold))
                Text(subtitle).font(.caption2).foregroundStyle(Color.ugMuted)
            }
            .frame(maxWidth: .infinity, alignment: .leading)
        }
    }

    private var energyCard: some View {
        let daily = store.dailyEnergy(for: todayKey)
        return UgCard {
            VStack(alignment: .leading, spacing: 6) {
                Text("Расход энергии за сегодня").font(.headline)
                if let daily = daily {
                    if let bmr = daily.bmrKcal {
                        metricLine("Организм без тренировок (BMR)", "\(formatKcal(bmr)) ккал")
                        metricLine("Шаги за сегодня (\(daily.steps))", "+\(formatKcal(daily.stepsKcal)) ккал")
                        metricLine("Тренировки за сегодня (\(daily.workoutsCount))", "+\(formatKcal(daily.workoutsKcal)) ккал")
                        Divider().overlay(Color.ugCardElevated)
                        metricLine("Расход за день", "\(formatKcalRange(daily.burnMinKcal, daily.burnMaxKcal)) ккал")
                    } else {
                        metricLine("Шаги за сегодня (\(daily.steps))", "+\(formatKcal(daily.stepsKcal)) ккал")
                        metricLine("Тренировки за сегодня (\(daily.workoutsCount))", "+\(formatKcal(daily.workoutsKcal)) ккал")
                    }
                    if daily.targetKcal != nil, daily.bmrKcal != nil {
                        Divider().overlay(Color.ugCardElevated)
                        metricLine("Цель по калориям", "\(formatKcalRange(daily.targetMinKcal, daily.targetMaxKcal)) ккал")
                        if let macro = daily.macroRange {
                            metricLine("Белки", "\(formatGrams(macro.proteinMinG))–\(formatGrams(macro.proteinMaxG)) г")
                            metricLine("Жиры", "\(formatGrams(macro.fatMinG))–\(formatGrams(macro.fatMaxG)) г")
                            metricLine("Углеводы", "\(formatGrams(macro.carbsMinG))–\(formatGrams(macro.carbsMaxG)) г")
                            metricLine("Клетчатка", "\(formatGrams(macro.fiberMinG))–\(formatGrams(macro.fiberMaxG)) г")
                        }
                        if let protein = daily.proteinTargetG, let fat = daily.fatTargetG, let carbs = daily.carbsTargetG {
                            Text("Опорные значения: Б \(formatGrams(protein)) · Ж \(formatGrams(fat)) · У \(formatGrams(carbs)) г. БЖУ считаются на опорный вес (целевой или здоровый при избытке массы), чтобы белки и жиры не «съедали» углеводы.")
                                .font(.caption)
                                .foregroundStyle(Color.ugMuted)
                        }
                    }
                    Text("Показаны диапазоны: BMR ±10%, шаги ±15%, тренировки ±20%. Шаги — ≈0,45 ккал на 1 кг веса за 1000 шагов сверх BMR; тренировки — (MET − 1) × 3,5 × вес / 200 × минуты.")
                        .font(.caption)
                        .foregroundStyle(Color.ugMuted)
                } else {
                    Text("Укажите текущий вес в профиле, чтобы рассчитать расход калорий.")
                        .font(.footnote)
                        .foregroundStyle(Color.ugMuted)
                }
            }
        }
    }

    private func metricLine(_ title: String, _ value: String) -> some View {
        HStack(alignment: .top) {
            Text(title).font(.footnote).foregroundStyle(Color.ugMuted)
            Spacer()
            Text(value).font(.footnote.weight(.semibold)).multilineTextAlignment(.trailing)
        }
    }

    private var weeklyWorkoutsCard: some View {
        let weekly = store.weeklyStats()
        return UgCard {
            VStack(alignment: .leading, spacing: 4) {
                Text("Тренировки за 7 дней").font(.headline)
                Text(workoutsLabel(weekly.count) + " · \(weekly.minutes) мин" + (store.effectiveWeightKg != nil ? " · ≈ \(formatKcal(weekly.kcal)) ккал" : ""))
                    .font(.subheadline.weight(.semibold))
                Text("Скользящее окно: 7 календарных дней включая сегодня.")
                    .font(.caption)
                    .foregroundStyle(Color.ugMuted)
            }
        }
    }

    @ViewBuilder
    private var measurementsHistory: some View {
        let items = store.data.measurements
        if !items.isEmpty {
            Text("История замеров").font(.headline).padding(.top, 4)
            ForEach(items.prefix(30)) { item in
                UgCard {
                    HStack(alignment: .top, spacing: 8) {
                        VStack(alignment: .leading, spacing: 2) {
                            Text("\(formatGrams(item.weightKg)) кг").font(.subheadline.weight(.semibold))
                            Text(formatDate(item.date)).font(.caption).foregroundStyle(Color.ugMuted)
                            if item.bodyFatPct != nil || item.waistCm != nil {
                                Text(
                                    [
                                        item.bodyFatPct.map { "жир \(formatGrams($0)) %" },
                                        item.waistCm.map { "талия \(formatGrams($0)) см" }
                                    ].compactMap { $0 }.joined(separator: " · ")
                                )
                                .font(.caption)
                                .foregroundStyle(Color.ugMuted)
                            }
                        }
                        Spacer()
                        Button(role: .destructive) {
                            store.deleteMeasurement(item.id)
                            store.toastMessage("Замер удалён")
                        } label: {
                            Image(systemName: "trash").font(.footnote)
                        }
                        .tint(.ugMuted)
                    }
                }
            }
        }
    }
}

struct AddMeasurementSheet: View {
    @EnvironmentObject private var store: AppStore
    @Environment(\.dismiss) private var dismiss

    @State private var weightText = ""
    @State private var bodyFatText = ""
    @State private var waistText = ""
    @State private var date = Date()

    var body: some View {
        NavigationStack {
            ScrollView {
                VStack(alignment: .leading, spacing: 12) {
                    UgCard {
                        VStack(alignment: .leading, spacing: 10) {
                            UgTextField(title: "Вес, кг (20–350)", text: $weightText, keyboard: .decimalPad)
                            UgTextField(title: "Процент жира, % (необязательно)", text: $bodyFatText, keyboard: .decimalPad)
                            UgTextField(title: "Талия, см (необязательно)", text: $waistText, keyboard: .decimalPad)
                            VStack(alignment: .leading, spacing: 4) {
                                Text("Дата").font(.caption).foregroundStyle(Color.ugMuted)
                                DatePicker(
                                    "", selection: $date,
                                    in: (Calendar.current.date(byAdding: .year, value: -10, to: Date()) ?? Date.distantPast)...Date(),
                                    displayedComponents: .date
                                )
                                .labelsHidden()
                            }
                        }
                    }
                    Text("Вес из последнего замера синхронизируется с профилем и используется в расчёте BMR, шагов и тренировок.")
                        .font(.caption)
                        .foregroundStyle(Color.ugMuted)
                    Button {
                        save()
                    } label: {
                        Text("Сохранить замер")
                            .font(.headline)
                            .frame(maxWidth: .infinity, minHeight: 50)
                    }
                    .buttonStyle(.borderedProminent)
                    .tint(.ugYellow)
                    .foregroundStyle(.black)
                }
                .padding(16)
            }
            .ugBackground()
            .scrollDismissesKeyboard(.interactively)
            .navigationTitle("Новый замер")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) {
                    Button("Отмена") { dismiss() }.tint(.ugYellow)
                }
            }
            .onAppear {
                if weightText.isEmpty, let weight = store.effectiveWeightKg {
                    weightText = formatGrams(weight)
                }
            }
        }
    }

    private func save() {
        guard let weight = parseNumber(weightText), (20.0...350.0).contains(weight) else {
            store.toastMessage("Вес должен быть от 20 до 350 кг")
            return
        }
        var bodyFat: Double? = nil
        if !bodyFatText.trimmingCharacters(in: .whitespaces).isEmpty {
            guard let value = parseNumber(bodyFatText), (2.0...70.0).contains(value) else {
                store.toastMessage("Процент жира должен быть от 2 до 70")
                return
            }
            bodyFat = value
        }
        var waist: Double? = nil
        if !waistText.trimmingCharacters(in: .whitespaces).isEmpty {
            guard let value = parseNumber(waistText), (20.0...300.0).contains(value) else {
                store.toastMessage("Талия должна быть от 20 до 300 см")
                return
            }
            waist = value
        }
        store.addMeasurement(date: date, weightKg: weight, bodyFatPct: bodyFat, waistCm: waist)
        store.toastMessage("Замер сохранён")
        dismiss()
    }
}
