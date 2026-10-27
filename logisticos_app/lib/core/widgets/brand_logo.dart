import 'package:flutter/material.dart';
import 'package:google_fonts/google_fonts.dart';
import '../theme/app_colors.dart';
import '../config/brand_config.dart';

class BrandLogo extends StatelessWidget {
  final bool darkMode;
  final double scale;

  const BrandLogo({
    super.key,
    this.darkMode = false,
    this.scale = 1.0,
  });

  @override
  Widget build(BuildContext context) {
    final textColor = darkMode ? AppColors.white : AppColors.darkBrown;

    return Column(
      mainAxisSize: MainAxisSize.min,
      children: [
        Image.asset(
          BrandConfig.logoAsset,
          height: 72 * scale,
        ),
        const SizedBox(height: 8),
        Text(
          BrandConfig.appName,
          style: GoogleFonts.montserrat(
            fontSize: 22 * scale,
            fontWeight: FontWeight.w800,
            color: textColor,
            letterSpacing: 0.5,
          ),
        ),
        Text(
          BrandConfig.subtitle,
          style: GoogleFonts.inter(
            fontSize: 12 * scale,
            fontWeight: FontWeight.w400,
            color: textColor.withOpacity(0.7),
            letterSpacing: 0.3,
          ),
        ),
      ],
    );
  }
}

class BrandLogoSmall extends StatelessWidget {
  const BrandLogoSmall({super.key});

  @override
  Widget build(BuildContext context) {
    return Image.asset(
      BrandConfig.logoAsset,
      height: 36,
    );
  }
}
