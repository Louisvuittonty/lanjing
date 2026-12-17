import Foundation
import Security

/// Synchronous operations are isolated with AccessStore; tests substitute memory only.
@MainActor
protocol APIKeySecureStore {
    func readKey() throws -> String?
    func saveKey(_ key: String) throws
    func deleteKey() throws
}

enum APIKeyStorageState: Equatable {
    case missing
    case previouslySavedButMissing
    case available
    case temporarilyUnavailable
    case signingMismatch
    case invalid
    case unavailable

    var title: String {
        switch self {
        case .missing: return "尚未保存密钥"
        case .previouslySavedButMissing: return "曾保存，但当前不可读"
        case .available: return "密钥已保存在本机"
        case .temporarilyUnavailable: return "钥匙串暂时不可读"
        case .signingMismatch: return "签名或钥匙串权限异常"
        case .invalid: return "钥匙串数据异常"
        case .unavailable: return "钥匙串不可用"
        }
    }

    var guidance: String? {
        switch self {
        case .missing, .available: return nil
        case .previouslySavedButMissing:
            return "本机曾保存过密钥，但当前安装包无法读取它。请用保存密钥时的同一个 Apple 开发团队和 Bundle ID 覆盖更新；如果刚重签，请检查钥匙串权限。"
        case .temporarilyUnavailable:
            return "钥匙串暂时不可读。设备刚重启时请先解锁一次，再点“重试读取”。密钥并未因此被删除。"
        case .signingMismatch:
            return "当前安装包的签名或钥匙串权限发生变化。请使用保存密钥时的同一个 Apple 开发团队和 Bundle ID 覆盖更新；更换团队无法读取旧密钥。"
        case .invalid:
            return "钥匙串中的密钥数据损坏或格式异常，请删除后重新保存。"
        case .unavailable:
            return "钥匙串暂不可用，请解锁设备后重试；如果刚刚重签，请检查签名团队和钥匙串权限。"
        }
    }

    var requiresRetry: Bool {
        switch self {
        case .previouslySavedButMissing, .temporarilyUnavailable, .signingMismatch, .unavailable: return true
        case .missing, .available, .invalid: return false
        }
    }
}

enum APIKeychainError: Error, LocalizedError {
    case status(OSStatus)
    case invalidStoredData

    /// Only fixed copy and a numeric OSStatus are exposed; never Security/NSError descriptions.
    var safeMessage: String {
        switch self {
        case .status(errSecInteractionNotAllowed), .status(errSecNotAvailable):
            return "钥匙串暂不可用，请解锁设备后重试。"
        case .status(errSecMissingEntitlement):
            return "签名缺少钥匙串访问权限（-34018），请检查签名工具与描述文件并重新签名。"
        case .status(let status) where status == errSecParam || status == errSecDecode || status == errSecInvalidItemRef:
            return "钥匙串数据暂时无法读取，请保留现有安装并检查重签权限（错误 \(status)）。"
        case .status(let status):
            return "钥匙串操作未成功（错误 \(status)），请稍后重试。"
        case .invalidStoredData:
            return "已保存的密钥数据无法读取，请重新保存或删除。"
        }
    }

    var storageState: APIKeyStorageState {
        switch self {
        case .invalidStoredData: return .invalid
        case .status(errSecInteractionNotAllowed), .status(errSecNotAvailable):
            return .temporarilyUnavailable
        case .status(errSecMissingEntitlement): return .signingMismatch
        case .status: return .unavailable
        }
    }

    var errorDescription: String? { safeMessage }
}

@MainActor
struct APIKeychain: APIKeySecureStore {
    static let accessibility = kSecAttrAccessibleAfterFirstUnlockThisDeviceOnly

    // Stable across app versions. No shared access group or extra entitlement.
    private var identity: [String: Any] {
        [kSecClass as String: kSecClassGenericPassword,
         kSecAttrService as String: "io.github.louisvuittonty.lanjing.wallhaven",
         kSecAttrAccount as String: "api-key",
         kSecAttrSynchronizable as String: false]
    }

    func readKey() throws -> String? {
        var query = identity
        query[kSecReturnData as String] = true
        query[kSecMatchLimit as String] = kSecMatchLimitOne
        var result: CFTypeRef?
        let status = SecItemCopyMatching(query as CFDictionary, &result)
        if status == errSecItemNotFound { return nil }
        guard status == errSecSuccess else { throw APIKeychainError.status(status) }
        guard let data = result as? Data, let key = String(data: data, encoding: .utf8) else {
            throw APIKeychainError.invalidStoredData
        }
        // Migrate keys saved by older builds while the item is readable.
        // Migration failure does not discard a successfully read credential;
        // the stricter prior protection remains and migration retries next launch.
        let accessibility: [String: Any] = [
            kSecAttrAccessible as String: Self.accessibility
        ]
        _ = SecItemUpdate(identity as CFDictionary, accessibility as CFDictionary)
        return key
    }

    func saveKey(_ key: String) throws {
        let normalized = try APIKeyFormat.normalize(key)
        let attributes: [String: Any] = [
            kSecValueData as String: Data(normalized.utf8),
            kSecAttrAccessible as String: Self.accessibility
        ]
        // Never delete before replacing: a failed write must preserve the old key.
        var status = SecItemUpdate(identity as CFDictionary, attributes as CFDictionary)
        if status == errSecItemNotFound {
            let item = identity.merging(attributes) { _, new in new }
            status = SecItemAdd(item as CFDictionary, nil)
            if status == errSecDuplicateItem {
                // Another writer inserted after our lookup; one atomic update suffices.
                status = SecItemUpdate(identity as CFDictionary, attributes as CFDictionary)
            }
        }
        guard status == errSecSuccess else { throw APIKeychainError.status(status) }
    }

    func deleteKey() throws {
        let status = SecItemDelete(identity as CFDictionary)
        guard status == errSecSuccess || status == errSecItemNotFound else {
            throw APIKeychainError.status(status)
        }
    }
}
