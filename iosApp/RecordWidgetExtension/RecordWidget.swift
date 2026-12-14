import SwiftUI
import WidgetKit

struct RecordWidgetEntry: TimelineEntry {
    let date: Date
    let config: RecordWidgetConfig?
    let theme: RecordWidgetTheme
}

struct RecordWidgetProvider: AppIntentTimelineProvider {

    func placeholder(in context: Context) -> RecordWidgetEntry {
        RecordWidgetEntry(date: .now, config: .placeholder, theme: .fallback)
    }

    func snapshot(for configuration: RecordWidgetConfigurationIntent, in context: Context) async -> RecordWidgetEntry {
        let entry = await entry(for: configuration)
        // Show a sample in the widget gallery before any preset is saved.
        if context.isPreview && entry.config == nil {
            return placeholder(in: context)
        }
        return entry
    }

    func timeline(for configuration: RecordWidgetConfigurationIntent, in context: Context) async -> Timeline<RecordWidgetEntry> {
        // The app reloads the timelines whenever the presets or the theme change.
        Timeline(entries: [await entry(for: configuration)], policy: .never)
    }

    private func entry(for configuration: RecordWidgetConfigurationIntent) async -> RecordWidgetEntry {
        let presetId: String?
        if let preset = configuration.preset {
            presetId = preset.id
        } else {
            presetId = await RecordWidgetPresetQuery().defaultResult()?.id
        }
        return RecordWidgetEntry(
            date: .now,
            config: presetId.flatMap(RecordWidgetStore.config(id:)),
            theme: RecordWidgetStore.theme()
        )
    }
}

struct RecordWidget: Widget {

    let kind = "RecordWidget"

    var body: some WidgetConfiguration {
        AppIntentConfiguration(
            kind: kind,
            intent: RecordWidgetConfigurationIntent.self,
            provider: RecordWidgetProvider()
        ) { entry in
            RecordWidgetView(entry: entry)
                .containerBackground(Color(hex: entry.theme.light), for: .widget)
        }
        .configurationDisplayName("Record Widget")
        .description("Record your frequent items with a tap")
        // The widget gallery opens on the smallest family, so the half width widget is the default.
        .supportedFamilies([.systemSmall, .systemMedium, .systemLarge])
        .contentMarginsDisabled()
    }
}

struct RecordWidgetView: View {

    @Environment(\.widgetFamily) private var family

    let entry: RecordWidgetEntry

    /// iOS widgets can't scroll, so the small and medium widgets show fewer items.
    private var maxItems: Int { family == .systemLarge ? 5 : 3 }

    var body: some View {
        if let config = entry.config {
            content(config: config)
        } else {
            Link(destination: RecordWidgetDeeplink.setup) {
                Text("Set up in \(RecordWidgetStore.appName())")
                    .font(.system(size: 15, weight: .medium))
                    .foregroundStyle(Color(hex: entry.theme.dark))
                    .frame(maxWidth: .infinity, maxHeight: .infinity)
            }
        }
    }

    private func content(config: RecordWidgetConfig) -> some View {
        // The pills move to a 2nd row in the narrow widgets, so fewer items fit. Show as many whole
        // items as fit, so the hidden count in the header stays right.
        let counts = Array((1...max(min(maxItems, config.items.count), 1)).reversed())
        return ViewThatFits(in: .vertical) {
            ForEach(counts, id: \.self) { count in
                itemList(config: config, count: count)
            }
        }
    }

    private func itemList(config: RecordWidgetConfig, count: Int) -> some View {
        let items = Array(config.items.prefix(count))
        let hiddenCount = config.items.count - items.count

        return VStack(alignment: .leading, spacing: 0) {
            // Open the app on the widget's book, without prefill.
            Link(destination: RecordWidgetDeeplink.book(bookId: config.bookId)) {
                HStack {
                    Text(config.bookName)
                        .font(.system(size: 16, weight: .bold))
                        .lineLimit(1)
                    Spacer()
                    if hiddenCount > 0 {
                        Text("+\(hiddenCount)")
                            .font(.system(size: 13, weight: .medium))
                    }
                }
                .foregroundStyle(Color(hex: entry.theme.light))
                .padding(.horizontal, 16)
                .padding(.vertical, 10)
                .background(Color(hex: entry.theme.dark))
            }

            ForEach(Array(items.enumerated()), id: \.offset) { index, item in
                Link(destination: RecordWidgetDeeplink.url(bookId: config.bookId, item: item)) {
                    itemRow(item: item, isLast: index == items.count - 1)
                }
            }

        }
        // Keep the book name at the top, the items which don't fit are cropped at the bottom.
        .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .top)
        .clipped()
    }

    private func itemRow(item: RecordWidgetItem, isLast: Bool) -> some View {
        VStack(alignment: .leading, spacing: 0) {
            // Show the name and the pills in the same row when there is enough room, otherwise
            // move the pills to the 2nd row.
            ViewThatFits(in: .horizontal) {
                HStack(spacing: 8) {
                    itemName(item.name)
                        .fixedSize()
                    pills(item: item)
                        .fixedSize()
                }
                .padding(.vertical, 4)

                VStack(alignment: .leading, spacing: 4) {
                    itemName(item.name)
                    pills(item: item)
                }
            }
            .frame(maxWidth: .infinity, alignment: .leading)
            .padding(.horizontal, 16)
            .padding(.vertical, 6)

            if !isLast {
                Rectangle()
                    .fill(Color(hex: entry.theme.lightBg))
                    .frame(height: 1)
            }
        }
    }

    private func itemName(_ name: String) -> some View {
        Text(name)
            .font(.system(size: 15, weight: .medium))
            .foregroundStyle(Color(hex: entry.theme.dark))
            .lineLimit(1)
    }

    private func pills(item: RecordWidgetItem) -> some View {
        HStack(spacing: 6) {
            pill(text: Text(item.category))
            if item.isIncome {
                pill(text: Text("Income"))
            }
        }
    }

    private func pill(text: Text) -> some View {
        text
            .font(.system(size: 12))
            .lineLimit(1)
            .foregroundStyle(Color(hex: entry.theme.light))
            .padding(.horizontal, 8)
            .padding(.vertical, 1)
            .background(Color(hex: entry.theme.primary), in: Capsule())
    }
}

private extension RecordWidgetConfig {
    /// The sample widget in the widget gallery, mirrors `Context.sampleRecordWidgetConfig()` on Android.
    /// Enough items to fill the large widget, the small and medium widgets show the first few.
    static var placeholder: RecordWidgetConfig {
        let food = String(localized: "Food")
        return RecordWidgetConfig(
            id: "placeholder",
            bookId: "",
            bookName: String(localized: "My Budget"),
            items: [
                RecordWidgetItem(type: "Expense", category: food, name: String(localized: "Morning Coffee")),
                RecordWidgetItem(type: "Expense", category: food, name: String(localized: "Lunch")),
                RecordWidgetItem(type: "Expense", category: String(localized: "Transport"), name: String(localized: "Commute")),
                RecordWidgetItem(type: "Expense", category: String(localized: "Daily"), name: String(localized: "Groceries")),
                RecordWidgetItem(type: "Income", category: String(localized: "Salary"), name: String(localized: "Salary")),
            ],
            createdOn: 0
        )
    }
}
