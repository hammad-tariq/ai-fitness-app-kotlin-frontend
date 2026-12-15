import UIKit

/// The app draws its own back buttons and hides the navigation bar, which also turns off
/// the edge swipe that goes back. This turns the swipe on again.
enum SwipeBack {
    /// Set while a page must not be left by swiping (a running workout asks first).
    static var blocked = false
}

extension UINavigationController: @retroactive UIGestureRecognizerDelegate {
    override open func viewDidLoad() {
        super.viewDidLoad()
        interactivePopGestureRecognizer?.delegate = self
    }

    public func gestureRecognizerShouldBegin(_ gestureRecognizer: UIGestureRecognizer) -> Bool {
        guard gestureRecognizer === interactivePopGestureRecognizer else { return true }
        return viewControllers.count > 1 && !SwipeBack.blocked
    }
}
