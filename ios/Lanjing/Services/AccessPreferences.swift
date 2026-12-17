import Foundation
import CryptoKit

/// Only a one-way fingerprint and authorization choices may leave the Keychain.
/// Versioned independently of the app; unknown/corrupt records fail closed.
struct RememberedAccess: Codable, Equatable, Sendable {
    var version = 1
    let keyFingerprint: String
    let isKeyVerified: Bool
    let sensitiveConsent: Bool

    var isValid: Bool {
        version == 1 && keyFingerprint.utf8.count == 64 &&
        keyFingerprint.utf8.allSatisfy({ (48...57).contains($0) || (97...102).contains($0) }) &&
        (!sensitiveConsent || isKeyVerified)
    }

    static func decode(_ data: Data) -> RememberedAccess? {
        guard let record = try? JSONDecoder().decode(Self.self, from: data), record.isValid else { return nil }
        return record
    }
}

enum APIKeyFingerprint {
    /// Call with the normalized credential, never persist the credential itself.
    static func make(for normalizedKey: String) -> String {
        SHA256.hash(data: Data(normalizedKey.utf8)).map { String(format: "%02x", $0) }.joined()
    }
}

@MainActor
protocol AccessPreferencesStore: AnyObject {
    var rememberedAccess: RememberedAccess? { get set }
    /// A non-secret marker lets the UI distinguish a fresh install from a
    /// previously saved key that the current signing identity cannot read.
    var hadSavedKey: Bool { get set }
}

/// Production adapter. A single encoded record prevents mixing different keys' flags.
@MainActor
final class UserDefaultsAccessPreferences: AccessPreferencesStore {
    private static let storageKey = "io.github.louisvuittonty.lanjing.wallhaven.remembered-access.v1"
    private static let savedKeyMarker = "io.github.louisvuittonty.lanjing.wallhaven.saved-key.v1"
    private let defaults: UserDefaults

    init(defaults: UserDefaults = .standard) { self.defaults = defaults }

    var rememberedAccess: RememberedAccess? {
        get {
            guard let data = defaults.data(forKey: Self.storageKey),
                  let record = RememberedAccess.decode(data) else {
                defaults.removeObject(forKey: Self.storageKey)
                return nil
            }
            return record
        }
        set {
            guard let newValue, newValue.isValid,
                  let data = try? JSONEncoder().encode(newValue) else {
                defaults.removeObject(forKey: Self.storageKey)
                return
            }
            defaults.set(data, forKey: Self.storageKey)
        }
    }

    var hadSavedKey: Bool {
        get {
            if let marker = defaults.object(forKey: Self.savedKeyMarker) as? Bool { return marker }
            // Older builds only persisted this one-way record after validating
            // a key; use its presence to migrate existing installations.
            guard defaults.data(forKey: Self.storageKey) != nil else { return false }
            defaults.set(true, forKey: Self.savedKeyMarker)
            return true
        }
        set { defaults.set(newValue, forKey: Self.savedKeyMarker) }
    }
}

/// Injectable, side-effect-free defaults for callers supplying a custom secure store.
/// Sharing this instance between AccessStores models a cold launch without UserDefaults.
@MainActor
final class MemoryAccessPreferences: AccessPreferencesStore {
    var rememberedAccess: RememberedAccess?
    var hadSavedKey: Bool

    init(rememberedAccess: RememberedAccess? = nil, hadSavedKey: Bool = false) {
        self.rememberedAccess = rememberedAccess
        self.hadSavedKey = hadSavedKey || rememberedAccess != nil
    }
}
