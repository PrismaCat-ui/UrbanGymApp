import Foundation
import Combine
import HealthKit

@MainActor
final class HealthStepsManager: ObservableObject {
    @Published var isAvailable: Bool = HKHealthStore.isHealthDataAvailable()
    @Published var isBusy: Bool = false

    private let store = HKHealthStore()
    private var didRequestThisSession = false

    private var stepType: HKQuantityType? {
        HKObjectType.quantityType(forIdentifier: .stepCount)
    }

    /// Запрашивает доступ (системный диалог показывается один раз) и возвращает шаги за сегодня.
    func fetchTodaySteps() async -> Int? {
        guard isAvailable, let type = stepType else { return nil }
        isBusy = true
        defer { isBusy = false }
        if !didRequestThisSession {
            do {
                try await store.requestAuthorization(toShare: Set<HKSampleType>(), read: Set<HKObjectType>([type]))
                didRequestThisSession = true
            } catch {
                return nil
            }
        }
        let start = Calendar.current.startOfDay(for: Date())
        let predicate = HKQuery.predicateForSamples(withStart: start, end: Date(), options: .strictStartDate)
        return await withCheckedContinuation { (continuation: CheckedContinuation<Int?, Never>) in
            let query = HKStatisticsQuery(
                quantityType: type,
                quantitySamplePredicate: predicate,
                options: .cumulativeSum
            ) { _, statistics, error in
                if error != nil {
                    continuation.resume(returning: nil)
                    return
                }
                let count = statistics?.sumQuantity()?.doubleValue(for: .count()) ?? 0
                continuation.resume(returning: Int(count.rounded()))
            }
            store.execute(query)
        }
    }
}
