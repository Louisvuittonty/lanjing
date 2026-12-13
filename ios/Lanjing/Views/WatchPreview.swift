import SwiftUI

struct WatchPreview: View {
    let wallpaper: Wallpaper
    let openEditor: () -> Void
    @Environment(\.dismiss) private var dismiss
    var body: some View {
        VStack(spacing: 16) {
            ZStack {
                VStack(spacing: 1) {
                    Text("表盘").font(.headline)
                    Text("预览").font(.caption2).foregroundStyle(.secondary)
                }
                HStack {
                    Button { dismiss() } label: { Image(systemName: "xmark").frame(width: 44, height: 44) }
                        .buttonStyle(.plain).lanjingGlass(cornerRadius: 22, interactive: true)
                        .accessibilityLabel("关闭")
                    Spacer()
                }
            }
            GeometryReader { geo in
                let w = min(238, geo.size.width * 0.72, geo.size.height * 396 / 484)
                ZStack(alignment: .bottomTrailing) {
                    RemoteImage(url: wallpaper.path, maxPixel: 880)
                    Text(Date(), style: .time).font(.system(size: w * 0.225, weight: .semibold, design: .rounded))
                        .minimumScaleFactor(0.48).lineLimit(1).foregroundStyle(.white).shadow(radius: 4)
                        .padding(w * 0.09)
                }
                .frame(width: w, height: w * 484 / 396)
                .clipShape(RoundedRectangle(cornerRadius: w * 0.22, style: .continuous))
                .overlay(RoundedRectangle(cornerRadius: w * 0.22, style: .continuous).strokeBorder(.black, lineWidth: w * 0.045))
                .padding(3)
                .background(.gray.gradient, in: RoundedRectangle(cornerRadius: w * 0.22 + 3, style: .continuous))
                .shadow(color: .black.opacity(0.2), radius: 12, y: 5)
                .frame(maxWidth: .infinity, maxHeight: .infinity)
            }
            Text("保存表盘图片后，在 iPhone「照片」中打开，轻点分享，选择“创建表盘”。")
                .font(.footnote).foregroundStyle(.secondary).multilineTextAlignment(.center)
                .fixedSize(horizontal: false, vertical: true)
            Button(action: openEditor) { Text("编辑表盘图片").bold().frame(maxWidth: .infinity).padding(.vertical, 8) }
                .buttonStyle(.borderedProminent).buttonBorderShape(.capsule)
        }
        .padding(20)
        .presentationDetents([.fraction(0.64), .large])
    }
}
