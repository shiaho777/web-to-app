import Foundation

var groups: [String: String] = [:]
for scalar in 0x4e00...0x9fff {
    let character = String(UnicodeScalar(scalar)!)
    guard let latin = character.applyingTransform(.mandarinToLatin, reverse: false) else { continue }
    let syllable = latin.folding(options: .diacriticInsensitive, locale: Locale(identifier: "zh_CN")).lowercased()
    guard !syllable.isEmpty, syllable.allSatisfy({ $0 >= "a" && $0 <= "z" }) else { continue }
    groups[syllable, default: ""] += character
}
for key in groups.keys.sorted() {
    print(key, groups[key]!)
}
