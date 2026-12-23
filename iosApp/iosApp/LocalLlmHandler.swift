import Foundation
import FoundationModels
import Shared

/// The Apple Foundation Models side of `LocalLlmBridge`. The Kotlin `SpeakResultParser` writes the
/// instructions and validates the result, this only runs the model.
///
/// FoundationModels is weakly linked, the app still deploys to iOS 16.6. Every use of it must be
/// behind an iOS 26 availability check.
final class LocalLlmHandler: NSObject, LocalLlmDelegate {

    func isSupported() -> Bool {
        guard #available(iOS 26.0, *) else { return false }

        switch SystemLanguageModel.default.availability {
        case .available:
            return true
        case .unavailable(.modelNotReady):
            // The system is still downloading the model, it's ready soon.
            return true
        case .unavailable:
            // Not eligible for Apple Intelligence, or the user turned it off.
            return false
        }
    }

    func parseRecord(
        instructions: String,
        text: String,
        type: CommonRecordType,
        onResult: @escaping (String?, KotlinDouble?, String?) -> Void,
        onError: @escaping (String) -> Void
    ) {
        guard #available(iOS 26.0, *) else {
            onError("Foundation Models requires iOS 26")
            return
        }

        let categories = LocalLlmBridge.shared.categories(type: type)
        Task {
            do {
                let record = try await Self.respond(
                    instructions: instructions,
                    text: text,
                    categories: categories
                )
                onResult(record.name, record.price.map { KotlinDouble(value: $0) }, record.category)
            } catch {
                onError(String(describing: error))
            }
        }
    }

    @available(iOS 26.0, *)
    private static func respond(
        instructions: String,
        text: String,
        categories: [String]
    ) async throws -> (name: String?, price: Double?, category: String?) {
        var properties: [DynamicGenerationSchema.Property] = [
            .init(
                name: "name",
                description: "What the money was spent on or received for",
                schema: DynamicGenerationSchema(type: String.self)
            ),
            .init(
                name: "price",
                description: "The amount as a plain number",
                schema: DynamicGenerationSchema(type: Double.self),
                isOptional: true
            ),
        ]
        if !categories.isEmpty {
            // Guided generation guarantees the category is one of the user's categories, they're
            // listed to the model in the schema.
            properties.append(
                .init(
                    name: "category",
                    description: "The category which fits the record the best",
                    schema: DynamicGenerationSchema(name: "Category", anyOf: categories),
                    isOptional: true
                )
            )
        }
        let schema = try GenerationSchema(
            root: DynamicGenerationSchema(name: "Record", properties: properties),
            dependencies: []
        )

        // The iOS 27 SDK renamed the label. Remove the fallback once CI no longer builds with Xcode 26.
        #if compiler(>=6.4)
        let options = GenerationOptions(samplingMode: .greedy)
        #else
        let options = GenerationOptions(sampling: .greedy)
        #endif

        let session = LanguageModelSession(instructions: instructions)
        let response = try await session.respond(
            to: text,
            schema: schema,
            options: options
        )
        let content = response.content
        return (
            name: try? content.value(String.self, forProperty: "name"),
            price: try? content.value(Double?.self, forProperty: "price"),
            category: categories.isEmpty ? nil : try? content.value(String?.self, forProperty: "category")
        )
    }
}
