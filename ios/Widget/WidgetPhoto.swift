import Foundation
import ImageIO
import UIKit

private final class NoRedirects: NSObject, URLSessionTaskDelegate {
    func urlSession(_ session: URLSession, task: URLSessionTask,
                    willPerformHTTPRedirection response: HTTPURLResponse, newRequest request: URLRequest,
                    completionHandler: @escaping (URLRequest?) -> Void) {
        completionHandler(nil)
    }
}

private struct Search: Decodable {
    let data: [Candidate]
}

private struct Candidate: Codable {
    struct Thumbs: Codable { let large: String }
    let id: String
    let purity: String
    let thumbs: Thumbs

    // Only the exact Wallhaven large JPEG for this ID, including on cache reads.
    var imageURL: URL? {
        guard purity == "sfw", id.utf8.count == 6,
              id.utf8.allSatisfy({ (48...57).contains($0) || (97...122).contains($0) }) else { return nil }
        let expected = "https://th.wallhaven.cc/lg/\(id.prefix(2))/\(id).jpg"
        guard thumbs.large == expected else { return nil }
        return URL(string: expected)
    }
}

private struct Record: Codable {
    let candidate: Candidate
    let data: Data

    var photo: WidgetPhoto? {
        let options: [CFString: Any] = [kCGImageSourceCreateThumbnailFromImageAlways: true,
                                        kCGImageSourceCreateThumbnailWithTransform: true,
                                        kCGImageSourceThumbnailMaxPixelSize: 1200]
        guard candidate.imageURL != nil, data.count <= 2_000_000,
              data.starts(with: [0xff, 0xd8, 0xff]),
              let source = CGImageSourceCreateWithData(data as CFData, nil),
              CGImageSourceGetStatus(source) == .statusComplete,
              let image = CGImageSourceCreateThumbnailAtIndex(source, 0, options as CFDictionary) else { return nil }
        return WidgetPhoto(id: candidate.id, image: UIImage(cgImage: image))
    }
}

struct WidgetPhoto {
    let id: String
    let image: UIImage

    private static let cache = URL.cachesDirectory.appendingPathComponent("last-sfw.plist")

    static func cached() -> WidgetPhoto? {
        guard let bytes = try? Data(contentsOf: cache), bytes.count < 2_100_000,
              let record = try? PropertyListDecoder().decode(Record.self, from: bytes) else { return nil }
        return record.photo
    }

    static func fetch() async -> WidgetPhoto? {
        let config = URLSessionConfiguration.ephemeral
        config.urlCache = nil
        config.urlCredentialStorage = nil
        config.httpCookieStorage = nil
        config.httpShouldSetCookies = false
        config.timeoutIntervalForRequest = 6
        config.timeoutIntervalForResource = 10
        let session = URLSession(configuration: config, delegate: NoRedirects(), delegateQueue: nil)
        defer { session.invalidateAndCancel() }

        func load(_ url: URL, type: String, limit: Int) async -> Data? {
            guard let (data, response) = try? await session.data(from: url),
                  let http = response as? HTTPURLResponse, http.statusCode == 200,
                  http.url == url, http.mimeType == type, data.count <= limit else { return nil }
            return data
        }

        guard let api = URL(string: "https://wallhaven.cc/api/v1/search?sorting=random&purity=100"),
              let json = await load(api, type: "application/json", limit: 512_000),
              let results = try? JSONDecoder().decode(Search.self, from: json),
              let candidate = results.data.filter({ $0.imageURL != nil }).randomElement(),
              let url = candidate.imageURL,
              let jpeg = await load(url, type: "image/jpeg", limit: 2_000_000) else { return nil }
        let record = Record(candidate: candidate, data: jpeg)
        guard let photo = record.photo else { return nil }
        try? PropertyListEncoder().encode(record).write(to: cache, options: .atomic)
        return photo
    }
}
