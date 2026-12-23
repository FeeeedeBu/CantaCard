import AppIntents
import SwiftUI
import WidgetKit

@main
struct CantaCardWidgets: WidgetBundle {
    var body: some Widget {
        FavoritesWidget()
        CardWidget()
    }
}

private func picture(_ card: WidgetCard) -> UIImage? {
    card.image.flatMap(SharedFolder.imageURL).flatMap { UIImage(contentsOfFile: $0.path) }
}

// MARK: Tessere preferite

struct FavoritesEntry: TimelineEntry {
    var date = Date.now
    var cards: [WidgetCard]?
}

struct FavoritesProvider: TimelineProvider {
    func placeholder(in context: Context) -> FavoritesEntry { FavoritesEntry(cards: SharedFolder.load()) }

    func getSnapshot(in context: Context, completion: @escaping (FavoritesEntry) -> Void) {
        completion(FavoritesEntry(cards: SharedFolder.load()))
    }

    // Niente orari: è l'app ad avvisare quando le tessere cambiano.
    func getTimeline(in context: Context, completion: @escaping (Timeline<FavoritesEntry>) -> Void) {
        completion(Timeline(entries: [FavoritesEntry(cards: SharedFolder.load())], policy: .never))
    }
}

struct FavoritesWidget: Widget {
    var body: some WidgetConfiguration {
        StaticConfiguration(kind: "preferite", provider: FavoritesProvider()) { entry in FavoritesContent(entry: entry) }
            .configurationDisplayName("Tessere preferite")
            .description("Le preferite, poi quelle usate di recente.")
            .supportedFamilies([.systemMedium, .systemLarge])
            .contentMarginsDisabled()
    }
}

private struct FavoritesContent: View {
    @Environment(\.widgetFamily) private var family
    let entry: FavoritesEntry

    var body: some View {
        FavoritesWidgetView(cards: entry.cards, rows: family == .systemLarge ? 3 : 1, image: picture)
            .padding(12)
            .containerBackground(for: .widget) { Color(uiColor: .systemBackground) }
    }
}

// MARK: Una tessera

struct CardEntity: AppEntity {
    static let typeDisplayRepresentation: TypeDisplayRepresentation = "Tessera"
    static let defaultQuery = CardEntityQuery()

    var id: String
    var name: String
    var displayRepresentation: DisplayRepresentation { DisplayRepresentation(title: "\(name)") }
}

struct CardEntityQuery: EntityQuery {
    func entities(for identifiers: [String]) async throws -> [CardEntity] {
        try await suggestedEntities().filter { identifiers.contains($0.id) }
    }

    func suggestedEntities() async throws -> [CardEntity] {
        (SharedFolder.load() ?? []).map { CardEntity(id: $0.id, name: $0.name) }
    }

    /// Appena aggiunto il widget mostra la prima tessera.
    func defaultResult() async -> CardEntity? { try? await suggestedEntities().first }
}

struct ChooseCardIntent: WidgetConfigurationIntent {
    static let title: LocalizedStringResource = "Scegli la tessera"

    @Parameter(title: "Tessera") var card: CardEntity?
}

struct CardEntry: TimelineEntry {
    var date = Date.now
    var card: WidgetCard?
    var missing = ""
}

struct CardProvider: AppIntentTimelineProvider {
    func placeholder(in context: Context) -> CardEntry { CardEntry(card: SharedFolder.load()?.first) }

    func snapshot(for configuration: ChooseCardIntent, in context: Context) async -> CardEntry { entry(configuration) }

    func timeline(for configuration: ChooseCardIntent, in context: Context) async -> Timeline<CardEntry> {
        Timeline(entries: [entry(configuration)], policy: .never)
    }

    private func entry(_ configuration: ChooseCardIntent) -> CardEntry {
        guard let cards = SharedFolder.load() else { return CardEntry(missing: "Apri CantaCard per vedere qui la tessera") }
        guard let id = configuration.card?.id else { return CardEntry(missing: "Tieni premuto e scegli la tessera") }
        return CardEntry(card: cards.first { $0.id == id }, missing: "Questa tessera non c'è più")
    }
}

struct CardWidget: Widget {
    var body: some WidgetConfiguration {
        AppIntentConfiguration(kind: "tessera", intent: ChooseCardIntent.self, provider: CardProvider()) { entry in
            CardWidgetView(card: entry.card, missing: entry.missing, image: picture)
                .widgetURL(entry.card?.url)
                .containerBackground(for: .widget) { entry.card.map { Color(argb: $0.color) } ?? Color(uiColor: .systemBackground) }
        }
        .configurationDisplayName("Tessera")
        .description("Una tessera a scelta, a un tocco dalla cassa.")
        .supportedFamilies([.systemSmall, .systemMedium])
    }
}
