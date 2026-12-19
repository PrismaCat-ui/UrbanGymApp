import SwiftUI
import Foundation

struct ProfileView: View {
    @EnvironmentObject private var store: AppStore
    @State private var initialized = false
    @State private var editing = false

    @State private var sex: Sex = .male
    @State private var birthDate: Date = Calendar.current.date(byAdding: .year, value: -25, to: Date()) ?? Date()
    @State private var heightText = "175"
    @State private var weightText = ""
    @State private var targetWeightText = ""
    @State private var goal: Goal = .maintain

    var body: some View {
        NavigationStack {
            ScrollView {
                VStack(alignment: .leading, spacing: 12) {
                    header
                    if store.profile == nil || editing {
                        formCard
                    }
                    if let profile = store.profile, !editing {
                        summaryCard(profile)
                        Button {
                            loadForm(from: profile)
                            editing = true
                        } label: {
                            Label("Редактировать профиль", systemImage: "pencil")
                                .font(.subheadline.weight(.semibold))
                                .frame(maxWidth: .infinity, minHeight: 46)
                        }
                        .buttonStyle(.bordered)
                        .tint(.ugYellow)
                    }
                    footerNote
                }
                .padding(.horizontal, 16)
                .padding(.top, 8)
                .padding(.bottom, 28)
            }
            .ugBackground()
            .scrollDismissesKeyboard(.interactively)
            .toolbar(.hidden, for: .navigationBar)
            .onAppear {
                if !initialized {
                    initialized = true
                    if let profile = store.profile {
                        loadForm(from: profile)
                        editing = false
                    } else {
                        editing = true
                    }
                }
            }
        }
    }

    private var header: some View {
        VStack(alignment: .leading, spacing: 2) {
            Text("Профиль")
                .font(.largeTitle.weight(.bold))
            Text("Пол, возраст, рост, вес и цель")
                .font(.caption)
                .foregroundStyle(Color.ugMuted)
        }
        .padding(.top, 4)
    }

    private var formCard: some View {
        VStack(alignment: .leading, spacing: 12) {
            UgCard {
                VStack(alignment: .leading, spacing: 10) {
                    Text(store.profile == nil ? "Заполните профиль" : "Данные профиля")
                        .font(.headline)
                    Picker("Пол", selection: $sex) {
                        ForEach(Sex.allCases) { item in
                            Text(item.label).tag(item)
                        }
                    }
                    .pickerStyle(.segmented)

                    VStack(alignment: .leading, spacing: 4) {
                        Text("Дата рождения").font(.caption).foregroundStyle(Color.ugMuted)
                        DatePicker(
                            "", selection: $birthDate,
                            in: (Calendar.current.date(byAdding: .year, value: -120, to: Date()) ?? Date.distantPast)...Date(),
                            displayedComponents: .date
                        )
                        .labelsHidden()
                    }

                    UgTextField(title: "Рост, см (100–250)", text: $heightText, keyboard: .decimalPad)
                    UgTextField(title: "Текущий вес, кг (20–350) — сохраняется как замер", text: $weightText, keyboard: .decimalPad)
                    UgTextField(title: "Целевой вес, кг (необязательно)", text: $targetWeightText, keyboard: .decimalPad)

                    Text("Цель").font(.caption).foregroundStyle(Color.ugMuted)
                    Picker("Цель", selection: $goal) {
                        ForEach(Goal.allCases) { item in
                            Text(item.shortLabel).tag(item)
                        }
                    }
                    .pickerStyle(.segmented)
                }
            }

            Button {
                saveProfile()
            } label: {
                Text("Сохранить профиль")
                    .font(.headline)
                    .frame(maxWidth: .infinity, minHeight: 50)
            }
            .buttonStyle(.borderedProminent)
            .tint(.ugYellow)
            .foregroundStyle(.black)

            if store.profile != nil {
                Button("Отмена") {
                    if let profile = store.profile {
                        loadForm(from: profile)
                    }
                    editing = false
                }
                .buttonStyle(.bordered)
                .tint(.ugMuted)
                .frame(maxWidth: .infinity)
            }
        }
    }

    private func summaryCard(_ profile: UserProfile) -> some View {
        let age = HealthCalc.age(birthDate: profile.birthDate)
        let weight = store.effectiveWeightKg ?? profile.weightKg
        return UgCard {
            VStack(alignment: .leading, spacing: 8) {
                Text("Мои данные").font(.headline)
                summaryRow("Пол", profile.sex.label)
                summaryRow("Возраст", "\(age) \(pluralRu(age, one: "год", few: "года", many: "лет"))")
                summaryRow("Рост", "\(formatGrams(profile.heightCm)) см")
                summaryRow("Текущий вес", weight.map { "\(formatGrams($0)) кг" } ?? "не указан")
                if let target = profile.targetWeightKg {
                    summaryRow("Целевой вес", "\(formatGrams(target)) кг")
                }
                summaryRow("Цель", profile.goal.label)
                summaryRow("Последний замер", store.latestMeasurement.map { formatDate($0.date) } ?? "нет")
            }
        }
    }

    private func summaryRow(_ title: String, _ value: String) -> some View {
        HStack(alignment: .top) {
            Text(title).font(.footnote).foregroundStyle(Color.ugMuted)
            Spacer()
            Text(value).font(.footnote.weight(.semibold)).multilineTextAlignment(.trailing)
        }
    }

    private var footerNote: some View {
        Text("Вес из профиля сохраняется как замер и синхронизируется с разделом «Прогресс». Если в замерах есть более свежий вес, для расчётов используется он. BMR считается по формуле Миффлина — Сан Жеора, цель и БЖУ — диапазонами от фактических шагов и тренировок.")
            .font(.caption)
            .foregroundStyle(Color.ugMuted)
    }

    private func loadForm(from profile: UserProfile) {
        sex = profile.sex
        birthDate = profile.birthDate
        heightText = formatGrams(profile.heightCm)
        let weight = store.effectiveWeightKg ?? profile.weightKg
        weightText = weight.map { formatGrams($0) } ?? ""
        targetWeightText = profile.targetWeightKg.map { formatGrams($0) } ?? ""
        goal = profile.goal
    }

    private func saveProfile() {
        guard let height = parseNumber(heightText), (100.0...250.0).contains(height) else {
            store.toastMessage("Рост должен быть от 100 до 250 см")
            return
        }
        guard let weight = parseNumber(weightText), (20.0...350.0).contains(weight) else {
            store.toastMessage("Вес должен быть от 20 до 350 кг")
            return
        }
        var target: Double? = nil
        if !targetWeightText.trimmingCharacters(in: .whitespaces).isEmpty {
            guard let value = parseNumber(targetWeightText), (20.0...350.0).contains(value) else {
                store.toastMessage("Целевой вес должен быть от 20 до 350 кг")
                return
            }
            target = value
        }
        guard birthDate <= Date() else {
            store.toastMessage("Дата рождения не может быть в будущем")
            return
        }
        let profile = UserProfile(
            sex: sex, birthDate: birthDate, heightCm: height, weightKg: weight,
            targetWeightKg: target, goal: goal, updatedAt: Date()
        )
        store.saveProfile(profile)
        editing = false
        store.toastMessage("Профиль сохранён")
    }
}
