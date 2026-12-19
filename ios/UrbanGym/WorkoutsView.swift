import SwiftUI
import Foundation

struct WorkoutsView: View {
    @EnvironmentObject private var store: AppStore
    @State private var type: WorkoutType = .strength
    @State private var durationText = "45"
    @State private var note = ""
    @State private var date = Date()

    private var weekly: WeeklyWorkoutStats { store.weeklyStats() }

    var body: some View {
        NavigationStack {
            ScrollView {
                VStack(alignment: .leading, spacing: 12) {
                    header
                    weeklyCard
                    addCard
                    historySection
                }
                .padding(.horizontal, 16)
                .padding(.top, 8)
                .padding(.bottom, 28)
            }
            .ugBackground()
            .scrollDismissesKeyboard(.interactively)
            .toolbar(.hidden, for: .navigationBar)
        }
    }

    private var header: some View {
        VStack(alignment: .leading, spacing: 2) {
            Text("Тренировки")
                .font(.largeTitle.weight(.bold))
            Text("Дневник нагрузок и недельная статистика")
                .font(.caption)
                .foregroundStyle(Color.ugMuted)
        }
        .padding(.top, 4)
    }

    private var weeklyCard: some View {
        UgCard {
            VStack(alignment: .leading, spacing: 6) {
                Text("За последние 7 дней")
                    .font(.caption)
                    .foregroundStyle(Color.ugMuted)
                Text("\(workoutsLabel(weekly.count)) · \(weekly.minutes) мин" +
                     (store.effectiveWeightKg != nil ? " · ≈ \(formatKcal(weekly.kcal)) ккал" : ""))
                    .font(.title3.weight(.bold))
                Text("Окно — 7 календарных дней включая сегодня. Калории тренировок — оценка по MET и весу: силовая 5,0 · кардио 8,0 · смешанная 6,5.")
                    .font(.caption)
                    .foregroundStyle(Color.ugMuted)
            }
        }
    }

    private var addCard: some View {
        UgCard {
            VStack(alignment: .leading, spacing: 10) {
                Text("Новая тренировка").font(.headline)
                Picker("Тип", selection: $type) {
                    ForEach(WorkoutType.allCases) { item in
                        Text(item.label).tag(item)
                    }
                }
                .pickerStyle(.segmented)

                HStack(alignment: .bottom, spacing: 10) {
                    UgTextField(title: "Минуты (1–720)", text: $durationText, keyboard: .numberPad)
                        .frame(width: 130)
                    VStack(alignment: .leading, spacing: 4) {
                        Text("Дата").font(.caption).foregroundStyle(Color.ugMuted)
                        DatePicker("", selection: $date, displayedComponents: .date)
                            .labelsHidden()
                            .datePickerStyle(.compact)
                    }
                    Spacer()
                }

                UgTextField(title: "Заметка (необязательно)", text: $note)

                Button {
                    let minutes = Int(Gtin.digits(durationText)) ?? 0
                    store.addWorkout(type: type, durationMin: minutes, date: date, note: note)
                    if (1...DailyEnergyCalculator.maxWorkoutMinutes).contains(minutes) {
                        store.toastMessage("Тренировка добавлена")
                        note = ""
                    }
                } label: {
                    Text("Добавить тренировку")
                        .font(.subheadline.weight(.semibold))
                        .frame(maxWidth: .infinity, minHeight: 46)
                }
                .buttonStyle(.borderedProminent)
                .tint(.ugYellow)
                .foregroundStyle(.black)
            }
        }
    }

    @ViewBuilder
    private var historySection: some View {
        let sorted = store.data.workouts.sorted { $0.date > $1.date }
        if sorted.isEmpty {
            UgCard {
                Text("Тренировок пока нет. Добавьте первую — она попадёт в расход за день и в недельную статистику.")
                    .font(.footnote)
                    .foregroundStyle(Color.ugMuted)
            }
        } else {
            Text("История").font(.headline).padding(.top, 4)
            ForEach(sorted.prefix(40)) { workout in
                UgCard {
                    HStack(alignment: .top, spacing: 8) {
                        VStack(alignment: .leading, spacing: 3) {
                            Text(workout.type.label).font(.subheadline.weight(.semibold))
                            Text("\(formatDate(workout.date)) · \(formatShortDate(workout.date).components(separatedBy: ", ").last ?? "")")
                                .font(.caption)
                                .foregroundStyle(Color.ugMuted)
                            Text("\(workout.durationMin) мин" + workoutKcalSuffix(workout))
                                .font(.footnote)
                                .foregroundStyle(Color.white.opacity(0.9))
                            if !workout.note.isEmpty {
                                Text(workout.note).font(.caption).foregroundStyle(Color.ugMuted)
                            }
                        }
                        Spacer()
                        Button(role: .destructive) {
                            store.deleteWorkout(workout.id)
                            store.toastMessage("Тренировка удалена")
                        } label: {
                            Image(systemName: "trash").font(.footnote)
                        }
                        .tint(.ugMuted)
                    }
                }
            }
        }
    }

    private func workoutKcalSuffix(_ workout: Workout) -> String {
        guard let weight = store.effectiveWeightKg else { return "" }
        let kcal = DailyEnergyCalculator.workoutKcal(type: workout.type, durationMin: workout.durationMin, weightKg: weight)
        return kcal > 0 ? " · ≈ \(formatKcal(kcal)) ккал" : ""
    }
}
