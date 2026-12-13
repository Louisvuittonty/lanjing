import SwiftUI
import UIKit
import CoreImage
import Vision
import Photos

// Top-left pixel coordinates, after rotation and reflection. The view and
// exporter use the same aperture; no screenshot or display scale involved.
struct EditorCrop: Equatable {
    var zoom: CGFloat = 1
    var focus = CGPoint(x: 0.5, y: 0.5)

    func rect(_ size: CGSize, ratio: CGFloat) -> CGRect {
        let w = min(size.width, size.height * ratio) / zoom
        let h = min(size.height, size.width / ratio) / zoom
        let x = min(size.width - w, max(0, focus.x * size.width - w / 2))
        let y = min(size.height - h, max(0, focus.y * size.height - h / 2))
        return CGRect(x: x, y: y, width: w, height: h)
    }

    func pixels(_ size: CGSize, ratio: CGFloat) -> CGRect {
        let r = rect(size, ratio: ratio)
        let w = max(1, r.width.rounded()), h = max(1, r.height.rounded())
        return CGRect(x: min(size.width - w, r.minX.rounded()),
                      y: min(size.height - h, r.minY.rounded()), width: w, height: h)
    }

    func moved(_ size: CGSize, ratio: CGFloat, scale: CGFloat, anchor: UnitPoint,
               translation: CGSize, frame: CGSize) -> Self {
        var next = self
        next.zoom = min(8, max(1, zoom * scale))
        let old = rect(size, ratio: ratio), new = next.rect(size, ratio: ratio)
        let x = old.midX + (anchor.x - 0.5) * (old.width - new.width)
        let y = old.midY + (anchor.y - 0.5) * (old.height - new.height)
        next.focus.x = (x - translation.width * new.width / max(frame.width, 1)) / size.width
        next.focus.y = (y - translation.height * new.height / max(frame.height, 1)) / size.height
        let bounded = next.rect(size, ratio: ratio)
        next.focus = CGPoint(x: bounded.midX / size.width, y: bounded.midY / size.height)
        return next
    }
}

private enum EditorLook: String, CaseIterable {
    case plain = "无", vivid = "增强", subject = "局部彩色", dusk = "暮金", film = "胶片", ice = "冷调", noir = "墨影"
}

private struct EditorStyle: Equatable {
    var turns = 0
    var mirror = false
    var look = EditorLook.plain
    var light = 0.0
}

private enum EditorFailure: Error { case subject, render, permission }

// One private, serial rendering queue per session; Vision runs only on demand.
private actor EditorRenderer {
    private lazy var context = CIContext(options: [.cacheIntermediates: false])
    private var mask: CIImage?

    private func foreground(_ image: CIImage) throws -> CIImage {
        if let mask { return mask }
        let handler = VNImageRequestHandler(ciImage: image, options: [:])
        let request = VNGenerateForegroundInstanceMaskRequest()
        do {
            try handler.perform([request])
            try Task.checkCancellation()
            guard let result = request.results?.first, !result.allInstances.isEmpty else {
                throw EditorFailure.subject
            }
            let buffer = try result.generateScaledMaskForImage(forInstances: result.allInstances, from: handler)
            let output = CIImage(cvPixelBuffer: buffer)
            mask = output
            return output
        } catch {
            try Task.checkCancellation()
            throw EditorFailure.subject
        }
    }

    private func filtered(_ image: CIImage, look: EditorLook) throws -> CIImage {
        switch look {
        case .plain: return image
        case .vivid:
            return image.applyingFilter("CIVibrance", parameters: ["inputAmount": 0.65])
                .applyingFilter("CIColorControls", parameters: ["inputContrast": 1.09, "inputSaturation": 1.12])
        case .dusk:
            return image.applyingFilter("CIPhotoEffectTransfer")
                .applyingFilter("CISepiaTone", parameters: ["inputIntensity": 0.22])
        case .film: return image.applyingFilter("CIPhotoEffectFade")
        case .ice: return image.applyingFilter("CIPhotoEffectProcess")
        case .noir: return image.applyingFilter("CIPhotoEffectNoir")
        case .subject:
            let matte = try foreground(image)
            let sx = image.extent.width / matte.extent.width, sy = image.extent.height / matte.extent.height
            let scaled = matte.transformed(by: CGAffineTransform(scaleX: sx, y: sy))
            return image.applyingFilter("CIBlendWithMask", parameters: [
                kCIInputMaskImageKey: scaled, kCIInputBackgroundImageKey: image.applyingFilter("CIPhotoEffectMono")
            ])
        }
    }

    func render(_ source: CGImage, style: EditorStyle, crop: CGRect? = nil) throws -> CGImage {
        try Task.checkCancellation()
        let input = CIImage(cgImage: source)
        let scale: CGFloat = crop == nil ? min(1, 1800 / max(input.extent.width, input.extent.height)) : 1
        let sx = max(1, (scale * input.extent.width).rounded()) / input.extent.width
        let sy = max(1, (scale * input.extent.height).rounded()) / input.extent.height
        let small = input.transformed(by: CGAffineTransform(scaleX: sx, y: sy))
        var image = try filtered(small, look: style.look)
        image = image.applyingFilter("CIExposureAdjust", parameters: ["inputEV": style.light])
        for _ in 0..<style.turns { image = image.oriented(.right) }
        if style.mirror { image = image.oriented(.upMirrored) }
        try Task.checkCancellation()
        var area = image.extent
        if let crop {
            area = CGRect(x: area.minX + crop.minX, y: area.maxY - crop.maxY,
                          width: crop.width, height: crop.height)
        }
        guard let output = context.createCGImage(image, from: area) else { throw EditorFailure.render }
        return output
    }
}

private struct EditorCanvas: View {
    let image: CGImage
    let size: CGSize
    let ratio: CGFloat
    let clock: Bool
    let watch: Bool
    @Binding var crop: EditorCrop
    @GestureState private var live: EditorCrop? = nil

    init(image: CGImage, size: CGSize, ratio: CGFloat, clock: Bool, watch: Bool, crop: Binding<EditorCrop>) {
        self.image = image
        self.size = size
        self.ratio = ratio
        self.clock = clock
        self.watch = watch
        _crop = crop
    }

    var body: some View {
        GeometryReader { box in
            let w = max(1, min(box.size.width, box.size.height * ratio))
            let frame = CGSize(width: w, height: w / ratio)
            let rect = (live ?? crop).rect(size, ratio: ratio)
            let scale = w / rect.width
            let radius = clock && watch ? w * 0.22 : 0
            ZStack {
                Image(decorative: image, scale: 1)
                    .resizable().interpolation(.high)
                    .frame(width: size.width * scale, height: size.height * scale)
                    .position(x: (size.width / 2 - rect.minX) * scale,
                              y: (size.height / 2 - rect.minY) * scale)
                if live != nil {
                    Path { path in
                        for i in [CGFloat(1)/3, CGFloat(2)/3] {
                            path.move(to: CGPoint(x: w * i, y: 0))
                            path.addLine(to: CGPoint(x: w * i, y: frame.height))
                            path.move(to: CGPoint(x: 0, y: frame.height * i))
                            path.addLine(to: CGPoint(x: w, y: frame.height * i))
                        }
                    }.stroke(.white.opacity(0.6), lineWidth: 0.7)
                } else if clock {
                    Text(Date.now, style: .time).foregroundStyle(.white)
                        .font(.system(size: min(w * 0.21, frame.height * 0.28), weight: .medium, design: .rounded))
                        .lineLimit(1).minimumScaleFactor(0.45).shadow(radius: 5)
                        .padding(w * 0.09)
                        .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: watch ? .topTrailing : .top)
                }
            }
            .frame(width: w, height: frame.height)
            .clipShape(RoundedRectangle(cornerRadius: radius))
            .overlay(RoundedRectangle(cornerRadius: radius).strokeBorder(.white.opacity(0.4), lineWidth: 1))
            .position(x: box.size.width / 2, y: box.size.height / 2)
            .contentShape(Rectangle())
            .gesture(gesture(frame, box.size))
            .onTapGesture(count: 2) { crop = EditorCrop() }
            .accessibilityElement(children: .ignore)
            .accessibilityLabel("裁剪画布")
            .accessibilityHint("拖动调整位置，双指缩放，轻点两下重置构图")
            .accessibilityAdjustableAction { direction in
                crop = crop.moved(size, ratio: ratio, scale: direction == .increment ? 1.25 : 0.8,
                                  anchor: .center, translation: .zero, frame: frame)
            }
        }
    }

    private func gesture(_ frame: CGSize, _ box: CGSize) -> some Gesture {
        let both = DragGesture(minimumDistance: 2).simultaneously(with: MagnifyGesture())
        func change(_ value: SimultaneousGesture<DragGesture, MagnifyGesture>.Value) -> EditorCrop {
            let a = value.second?.startAnchor ?? .center
            let x = 0.5 + (a.x - 0.5) * box.width / frame.width
            let y = 0.5 + (a.y - 0.5) * box.height / frame.height
            return crop.moved(size, ratio: ratio, scale: value.second?.magnification ?? 1,
                              anchor: UnitPoint(x: x, y: y), translation: value.first?.translation ?? .zero, frame: frame)
        }
        return both.updating($live) { value, state, _ in state = change(value) }
            .onEnded { crop = change($0) }
    }
}

private struct EditorShare: UIViewControllerRepresentable {
    let image: UIImage
    func makeUIViewController(context: Context) -> UIActivityViewController {
        UIActivityViewController(activityItems: [image], applicationActivities: nil)
    }
    func updateUIViewController(_ controller: UIActivityViewController, context: Context) {}
}

// Present with a currently verified detail. Do not carry a session across
// a change of content grant, even if the new grant also allows this image.
@MainActor
struct WallpaperEditor: View {
    let wallpaper: Wallpaper
    @EnvironmentObject private var access: AccessStore
    @ObservedObject private var blocked = BlockedWallpaperStore.shared
    @Environment(\.dismiss) private var dismiss
    @State private var revision: UUID?
    @State private var original: Wallpaper?
    @State private var revoked = false
    @State private var renderer = EditorRenderer()
    @State private var source: CGImage?
    @State private var preview: CGImage?
    @State private var displayed: EditorStyle?
    @State private var style = EditorStyle()
    @State private var crop = EditorCrop()
    @State private var ratio = Ratio.original
    @State private var clock = false
    @State private var filters = false
    @State private var retry = 0
    @State private var failure: String?
    @State private var note: String?
    @State private var work: Task<Void, Never>?
    @State private var share: UIImage?

    private enum Ratio: String, CaseIterable { case original = "原始", screen = "屏幕", watch = "手表", square = "方形" }
    private let mint = LanjingTheme.accent

    init(wallpaper: Wallpaper, watch: Bool = false, turns: Int = 0) {
        self.wallpaper = wallpaper
        _ratio = State(initialValue: watch ? .watch : .original)
        _clock = State(initialValue: watch)
        _style = State(initialValue: EditorStyle(turns: turns))
    }

    private var allowed: Bool {
        !revoked && (revision == nil || revision == access.revision) && (original == nil || original == wallpaper)
            && access.snapshot.canView(wallpaper) && !blocked.contains(wallpaper.id)
    }

    private var size: CGSize {
        guard let source else { return CGSize(width: 1, height: 1) }
        let w = CGFloat(source.width), h = CGFloat(source.height)
        return style.turns.isMultiple(of: 2) ? CGSize(width: w, height: h) : CGSize(width: h, height: w)
    }

    private func aspect(_ screen: CGSize) -> CGFloat {
        switch ratio {
        case .original: return size.width / size.height
        case .screen: return max(1, screen.width) / max(1, screen.height)
        case .watch: return 396.0 / 484.0
        case .square: return 1
        }
    }

    var body: some View {
        GeometryReader { box in
            let screen = CGSize(width: box.size.width + box.safeAreaInsets.leading + box.safeAreaInsets.trailing,
                                height: box.size.height + box.safeAreaInsets.top + box.safeAreaInsets.bottom)
            let value = aspect(screen)
            VStack(spacing: 6) {
                header(value)
                if allowed {
                    if source != nil {
                        canvas(value)
                        controls(value, compact: box.size.height < 480)
                            .disabled(work != nil)
                    } else if let failure {
                        ContentUnavailableView {
                            Label("无法载入壁纸", systemImage: "photo.badge.exclamationmark")
                        } description: { Text(failure) } actions: {
                            Button("重新加载") { retry += 1 }
                        }
                    } else {
                        ProgressView("正在载入高清图片…").frame(maxWidth: .infinity, maxHeight: .infinity)
                    }
                } else {
                    ContentUnavailableView("已停止编辑", systemImage: "eye.slash",
                                           description: Text("访问权限或壁纸已变更，请返回详情页。"))
                }
            }
            .padding(.horizontal, 12)
        }
        .background(LanjingTheme.canvas.ignoresSafeArea())
        .tint(mint)
        .task(id: allowed ? retry : -1) { await load() }
        .onChange(of: allowed, initial: true) { _, ok in if !ok { stop() } }
        .onDisappear { work?.cancel() }
        .sheet(isPresented: Binding(get: { allowed && share != nil }, set: { if !$0 { share = nil } })) {
            if allowed, let share { EditorShare(image: share) }
        }
        .alert("壁纸编辑", isPresented: Binding(get: { note != nil }, set: { if !$0 { note = nil } })) {
            Button("好", role: .cancel) { note = nil }
        } message: { Text(note ?? "") }
    }

    private func header(_ value: CGFloat) -> some View {
        HStack(spacing: 5) {
            Button { stop(); dismiss() } label: {
                Image(systemName: "xmark").frame(width: 44, height: 44)
            }.accessibilityLabel("关闭编辑器").foregroundStyle(.primary)
            Text("编辑壁纸").font(.headline)
            Spacer()
            if allowed && source != nil {
                Group {
                    Button { export(value, saving: false) } label: {
                        Image(systemName: "square.and.arrow.up").frame(width: 44, height: 44)
                    }.accessibilityLabel("分享编辑后的图片")
                    Button("保存") { export(value, saving: true) }
                        .buttonStyle(.borderedProminent).buttonBorderShape(.capsule)
                        .foregroundStyle(.white).accessibilityLabel("保存编辑后的图片到相册")
                }.disabled(work != nil || style != displayed)
            }
        }.lineLimit(1)
    }

    private func canvas(_ value: CGFloat) -> some View {
        ZStack {
            Color.black
            if let preview {
                EditorCanvas(image: preview, size: size, ratio: value, clock: clock,
                             watch: ratio == .watch, crop: $crop)
                    .padding(6)
                    .allowsHitTesting(work == nil && displayed == style)
            }
            if work != nil || displayed != style {
                ProgressView(work != nil ? "正在导出…" : style.look == .subject ? "正在识别主体…" : "正在调色…")
                    .padding().background(.ultraThinMaterial, in: RoundedRectangle(cornerRadius: 16))
            }
        }
        .clipped().clipShape(RoundedRectangle(cornerRadius: 16))
        .task(id: style) { await updatePreview() }
    }

    private func controls(_ value: CGFloat, compact: Bool) -> some View {
        let pixels = crop.pixels(size, ratio: value)
        let hint = clock ? "时钟和圆角仅供预览" : "拖动构图 · 双指缩放 · 双击复位"
        return VStack(spacing: 4) {
            if !compact {
                HStack {
                    Text(hint).foregroundStyle(.secondary)
                    Spacer()
                    Text("\(Int(pixels.width)) × \(Int(pixels.height))").monospacedDigit()
                }.font(.caption).lineLimit(1).minimumScaleFactor(0.7)
            }
            if filters {
                options
                HStack {
                    Image(systemName: "sun.max")
                    Slider(value: $style.light, in: -1...1, step: 0.05).accessibilityLabel("曝光")
                    Text(style.light, format: .number.precision(.fractionLength(2)))
                        .monospacedDigit().frame(width: 52)
                }.font(.footnote).padding(.horizontal, 8)
            } else {
                options
            }
            toolbar
        }.padding(.bottom, 4)
    }

    private var options: some View {
        ScrollView(.horizontal, showsIndicators: false) {
            HStack(spacing: 8) {
                if filters {
                    ForEach(EditorLook.allCases, id: \.self) { look in
                        choice(look.rawValue, selected: style.look == look) { style.look = look }
                    }
                } else {
                    ForEach(Ratio.allCases, id: \.self) { option in
                        choice(option.rawValue, selected: ratio == option) {
                            ratio = option
                            crop = EditorCrop()
                        }
                    }
                }
            }
        }.scrollBounceBehavior(.basedOnSize)
    }

    private func choice(_ title: String, selected: Bool, action: @escaping () -> Void) -> some View {
        Button(action: action) {
            Text(title).font(.subheadline.weight(.medium)).lineLimit(1)
                .padding(.horizontal, 16).frame(height: 35)
                .foregroundStyle(selected ? mint : Color.primary)
                .background(selected ? mint.opacity(0.18) : Color.primary.opacity(0.08), in: Capsule())
                .frame(height: 44).contentShape(Rectangle())
        }.accessibilityAddTraits(selected ? .isSelected : [])
    }

    private var toolbar: some View {
        HStack(spacing: 0) {
            tool("裁剪", "crop", !filters) { filters = false }
            tool("滤镜", "camera.filters", filters) { filters = true }
            tool("旋转", "rotate.right") {
                style.turns = (style.turns + (style.mirror ? 3 : 1)) % 4
                crop.focus = CGPoint(x: 1 - crop.focus.y, y: crop.focus.x)
            }
            tool("翻转", "arrow.left.and.right.righttriangle.left.righttriangle.right", style.mirror) {
                style.mirror.toggle()
                crop.focus.x = 1 - crop.focus.x
            }
            tool("时钟", "clock", clock) { clock.toggle() }
            tool("重置", "arrow.counterclockwise") {
                crop = EditorCrop(); style = EditorStyle(); ratio = .original; clock = false
            }
        }
    }

    private func tool(_ title: String, _ icon: String, _ active: Bool = false,
                      action: @escaping () -> Void) -> some View {
        Button(action: action) {
            VStack(spacing: 4) {
                Image(systemName: icon).font(.system(size: 18, weight: .medium))
                Text(title).font(.caption2).lineLimit(1).minimumScaleFactor(0.7)
            }.frame(maxWidth: .infinity, minHeight: 49).contentShape(Rectangle())
        }.foregroundStyle(active ? mint : Color.primary)
            .accessibilityLabel(Text(title)).accessibilityAddTraits(active ? .isSelected : [])
    }

    private func stop() {
        revoked = true
        work?.cancel()
        share = nil; source = nil; preview = nil; note = nil
        renderer = EditorRenderer() // release the session-specific foreground matte
    }

    private func load() async {
        guard allowed, source == nil, !Task.isCancelled else { return }
        revision = access.revision
        original = wallpaper
        failure = nil
        do {
            guard Int64(wallpaper.fileSize) <= ImagePipeline.maximumDownloadBytes else { throw ImagePipelineError.tooLarge }
            let image = try await ImagePipeline.shared.image(for: wallpaper.path, maxPixel: 4096)
            try Task.checkCancellation()
            guard allowed else { return }
            guard let bitmap = image.cgImage else { throw ImagePipelineError.invalidImage }
            source = bitmap
        } catch {
            guard !Task.isCancelled, allowed else { return }
            failure = (error as? ImagePipelineError)?.errorDescription ?? "图片载入失败，请稍后重试。"
        }
    }

    private func updatePreview() async {
        guard allowed, let source, style != displayed else { return }
        let target = style
        do {
            if displayed?.light != target.light { try await Task.sleep(for: .milliseconds(65)) }
            let result = try await renderer.render(source, style: target)
            guard !Task.isCancelled, allowed, style == target else { return }
            preview = result
            displayed = target
        } catch {
            guard !Task.isCancelled, allowed, style == target else { return }
            if target.look == .subject {
                style.look = .plain
                note = "未能识别前景主体，或此设备不支持主体识别。已切回无滤镜。"
            } else {
                style = displayed ?? EditorStyle()
                if displayed == nil { preview = source; displayed = style }
                note = "无法生成预览，请尝试其他效果。"
            }
        }
    }

    private func export(_ value: CGFloat, saving: Bool) {
        guard allowed, work == nil, let source, displayed == style else { return }
        let area = crop.pixels(size, ratio: value)
        let target = style
        work = Task { @MainActor in
            defer { work = nil }
            do {
                guard allowed, !Task.isCancelled else { return }
                if saving {
                    var status = PHPhotoLibrary.authorizationStatus(for: .addOnly)
                    if status == .notDetermined {
                        status = await PHPhotoLibrary.requestAuthorization(for: .addOnly)
                    }
                    guard allowed, !Task.isCancelled else { return }
                    guard status == .authorized || status == .limited else { throw EditorFailure.permission }
                }
                let result = try await renderer.render(source, style: target, crop: area)
                guard allowed, !Task.isCancelled else { return }
                let image = UIImage(cgImage: result)
                if saving {
                    // The system owns a submitted change; it cannot be recalled.
                    try await PHPhotoLibrary.shared().performChanges {
                        _ = PHAssetChangeRequest.creationRequestForAsset(from: image)
                    }
                    guard allowed, !Task.isCancelled else { return }
                    note = "已将编辑后的图片保存到相册，原图不变。"
                } else {
                    share = image
                }
            } catch {
                guard allowed, !Task.isCancelled else { return }
                if case EditorFailure.permission = error {
                    note = "无法添加照片。请在系统设置的「岚镜 → 照片」中允许添加照片后重试。"
                } else {
                    note = "导出失败，请检查设备空间或更换滤镜后重试。"
                }
            }
        }
    }
}
