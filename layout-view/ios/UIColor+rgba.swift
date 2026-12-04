internal import NitroUIRenderer
internal import UIKit

extension UIColor {
  /// The color packed as 0xRRGGBBAA, or nil if it cannot be converted to RGB.
  var rgba: UInt32? {
    var red: CGFloat = 0
    var green: CGFloat = 0
    var blue: CGFloat = 0
    var alpha: CGFloat = 0
    guard getRed(&red, green: &green, blue: &blue, alpha: &alpha),
          red.isFinite, green.isFinite, blue.isFinite, alpha.isFinite else {
      return nil
    }

    func byte(_ component: CGFloat) -> UInt32 {
      return UInt32((min(1, max(0, component)) * 255).rounded())
    }
    return (byte(red) << 24) | (byte(green) << 16) | (byte(blue) << 8) | byte(alpha)
  }
}
