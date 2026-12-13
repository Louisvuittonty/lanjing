import SwiftUI
import UIKit

/// A double back is not interactive. Move just the departing surface, leaving
/// the system free to animate the real tab bar and UISearchTextField at once.
/// A normal pop, a swipe, and keyboard focus remain entirely system owned.
@MainActor
final class ShortcutMotion {
    weak var marker: UIViewController?
    private weak var card: UIView?
    private var animator: UIViewPropertyAnimator?

    func cancel() {
        if animator?.state == .active { animator?.stopAnimation(true) }
        animator = nil
        card?.removeFromSuperview()
        card = nil
    }

    /// Snapshot only the visible app controller, never the window or keyboard.
    /// Nothing is encoded or stored; UIKit releases the transient surface on exit.
    func prepare() -> Bool {
        guard card == nil, let marker, let nav = marker.navigationController,
              let top = nav.topViewController, nav.viewControllers.count >= 3,
              marker.viewIfLoaded?.window != nil, nav.transitionCoordinator == nil,
              let content = top.viewIfLoaded, marker.view.isDescendant(of: content),
              let host = nav.view.superview, let window = host.window,
              window.windowScene?.activationState == .foregroundActive,
              !content.bounds.isEmpty, !UIAccessibility.isReduceMotionEnabled,
              let card = content.snapshotView(afterScreenUpdates: false) else { return false }
        card.frame = content.convert(content.bounds, to: host)
        card.isUserInteractionEnabled = false
        card.accessibilityElementsHidden = true
        card.layer.cornerCurve = .continuous
        card.clipsToBounds = true
        // Place it above the navigation content, NOT above UITabBarController.
        host.insertSubview(card, aboveSubview: nav.view)
        self.card = card
        // Reveal the system bar beneath the same tap, before SwiftUI's next
        // layout pass. The landing still controls the native search morph.
        if #available(iOS 26.0, *), let tabs = nav.tabBarController, tabs.isTabBarHidden {
            tabs.setTabBarHidden(false, animated: false)
        }
        return true
    }

    func slide() {
        guard let card else { return }
        let direction: CGFloat = card.effectiveUserInterfaceLayoutDirection == .rightToLeft ? -1 : 1
        let distance = direction * (card.bounds.width + 4)
        let motion = UIViewPropertyAnimator(duration: 0.405,
            controlPoint1: CGPoint(x: 0.28, y: 0.42), controlPoint2: CGPoint(x: 0.25, y: 1)) {
            card.transform = CGAffineTransform(translationX: distance, y: 0)
            card.layer.cornerRadius = min(55, card.bounds.width * 0.13)
        }
        motion.addCompletion { [weak self, weak card] _ in
            card?.removeFromSuperview()
            if self?.card === card { self?.animator = nil; self?.card = nil }
        }
        animator = motion
        motion.startAnimation()
    }
}

/// Resolve the exact scene/stack that owns the tapped detail, never a global window.
struct ShortcutAnchor: UIViewControllerRepresentable {
    let motion: ShortcutMotion
    func makeUIViewController(context: Context) -> UIViewController {
        let marker = UIViewController()
        marker.view.isUserInteractionEnabled = false
        marker.view.accessibilityElementsHidden = true
        motion.marker = marker
        return marker
    }
    func updateUIViewController(_ controller: UIViewController, context: Context) {
        motion.marker = controller
    }
}
