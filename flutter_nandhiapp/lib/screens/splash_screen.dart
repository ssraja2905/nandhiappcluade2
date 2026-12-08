// NandhiApp 3D glowing splash with lossless logo sound (Flutter Android & iOS, 4.0 s).
//
// Timeline (seconds), matched to assets/audio/nandhi_logo_sound.wav:
//   0.05-1.55  bull bellow  -> red N + horns zoom out to place (3D, glowing)
//   1.60-2.80  Ferrari rev  -> car zooms in from behind and fits inside the logo
//   2.80-3.30  rev peak     -> impact, white bull's-eye shapes open
//   2.85-3.95  rev fades    -> 3D name wipes in, red line, light sweep, tagline

import 'dart:async';
import 'dart:math' as math;
import 'dart:ui' show ImageFilter;

import 'package:audioplayers/audioplayers.dart';
import 'package:flutter/material.dart';
import 'package:flutter/scheduler.dart';

/// Compatibility wrapper used by main.dart for startup and replay splash.
class NandhiStartupSplashScreen extends StatelessWidget {
  const NandhiStartupSplashScreen({
    super.key,
    required this.onAnimationComplete,
  });

  final VoidCallback onAnimationComplete;

  @override
  Widget build(BuildContext context) {
    return NandhiSplashScreen(onFinished: onAnimationComplete);
  }
}

class NandhiSplashScreen extends StatefulWidget {
  const NandhiSplashScreen({super.key, required this.onFinished});

  final VoidCallback onFinished;

  /// If the sound is heard slightly BEFORE the picture on some phones
  /// (Bluetooth, slow devices), raise this to delay the animation.
  static const Duration animationDelay = Duration.zero;

  @override
  State<NandhiSplashScreen> createState() => _NandhiSplashScreenState();
}

class _NandhiSplashScreenState extends State<NandhiSplashScreen>
    with SingleTickerProviderStateMixin {
  static const _red = Color(0xFFE0121A);
  static const _durationS = 4.0;
  static const _logoAspect = 1180 / 1206;
  static const _wordAspect = 1300 / 433;

  static const _glowN = 'assets/images/logo_glow_n.png';
  static const _glowCE = 'assets/images/logo_glow_ce.png';
  static const _redPng = 'assets/images/logo_layer_red.png';
  static const _carPng = 'assets/images/logo_layer_car.png';
  static const _eyesPng = 'assets/images/logo_layer_eyes.png';
  static const _wordPng = 'assets/images/logo_wordmark.png';
  static const _wordGlow = 'assets/images/logo_wordmark_glow.png';
  static const _sound = 'audio/nandhi_logo_sound.wav';

  late final AnimationController _c = AnimationController(
    vsync: this,
    duration: const Duration(milliseconds: 4000),
  );
  final AudioPlayer _player = AudioPlayer();
  bool _completed = false;
  bool _soundReady = false;

  @override
  void initState() {
    super.initState();
    SchedulerBinding.instance.addPostFrameCallback((_) => _start());
  }

  void _completeOnce() {
    if (!_completed && mounted) {
      _completed = true;
      widget.onFinished();
    }
  }

  Future<void> _prepareAudio() async {
    try {
      await _player
          .setPlayerMode(PlayerMode.lowLatency)
          .timeout(const Duration(seconds: 2));
      await _player
          .setSource(AssetSource(_sound))
          .timeout(const Duration(seconds: 2));
      _soundReady = true;
    } catch (_) {
      // Fallback to standard mediaPlayer mode if a device's lowLatency pool rejects WAV size
      try {
        await _player
            .setPlayerMode(PlayerMode.mediaPlayer)
            .timeout(const Duration(seconds: 2));
        await _player
            .setSource(AssetSource(_sound))
            .timeout(const Duration(seconds: 2));
        _soundReady = true;
      } catch (_) {
        _soundReady = false;
      }
    }
  }

  Future<void> _start() async {
    // Load everything first so sound and animation can start together.
    await Future.wait([
      for (final p in [
        _glowN,
        _glowCE,
        _redPng,
        _carPng,
        _eyesPng,
        _wordPng,
        _wordGlow,
      ])
        precacheImage(AssetImage(p), context).catchError((_) {}),
      _prepareAudio(),
    ]);
    if (!mounted) return;
    if (_soundReady) {
      unawaited(_player.resume().catchError((_) {})); // sound starts...
    }
    if (NandhiSplashScreen.animationDelay > Duration.zero) {
      await Future.delayed(NandhiSplashScreen.animationDelay);
    }
    try {
      await _c.forward(); // ...and the animation starts with it
    } finally {
      _completeOnce();
    }
  }

  @override
  void dispose() {
    _c.dispose();
    unawaited(_player.stop().catchError((_) {}));
    _player.dispose();
    super.dispose();
  }

  // Progress (0..1) of time t between a and b, shaped by a curve.
  double _seg(double t, double a, double b, [Curve curve = Curves.easeOut]) =>
      curve.transform(((t - a) / (b - a)).clamp(0.0, 1.0));

  Widget _blur(Widget child, double sigma) => sigma > 0.1
      ? ImageFiltered(
          imageFilter: ImageFilter.blur(sigmaX: sigma, sigmaY: sigma),
          child: child,
        )
      : child;

  // White light sweep painted only over the visible shapes of [child].
  Widget _sweep(Widget child, double p) => ShaderMask(
        blendMode: BlendMode.srcATop,
        shaderCallback: (rect) {
          if (p <= 0.001 || p >= 0.999) {
            return const LinearGradient(
              colors: [Color(0x00FFFFFF), Color(0x00FFFFFF)],
            ).createShader(rect);
          }
          final dx = rect.width * (p * 2.2 - 0.6);
          return const LinearGradient(
            colors: [Color(0x00FFFFFF), Color(0xE6FFFFFF), Color(0x00FFFFFF)],
          ).createShader(Rect.fromLTWH(
            dx - rect.width * 0.3,
            0,
            rect.width * 0.6,
            rect.height,
          ));
        },
        child: child,
      );

  @override
  Widget build(BuildContext context) {
    final size = MediaQuery.of(context).size;
    final markW = math.min(size.width * 0.76, 302.0);
    final wordW = math.min(size.width * 0.83, 343.0);

    return Scaffold(
      backgroundColor: const Color(0xFF050505),
      body: AnimatedBuilder(
        animation: _c,
        builder: (context, _) {
          final t = _c.value * _durationS;

          final glow = _seg(t, 0, 1, Curves.linear);
          final nV = _seg(t, 0.05, 1.55, const Cubic(.16, .85, .25, 1));
          final nAlpha = _seg(t, 0.05, 0.5, Curves.linear);
          final hit = math.sin(_seg(t, 2.7, 3.1, Curves.linear) * math.pi);
          final carV = _seg(t, 1.6, 2.8, const Cubic(.35, .2, .25, 1));
          final carAlpha = _seg(t, 1.6, 2.1, Curves.linear);
          final eyeV = _seg(t, 2.8, 3.3, const Cubic(.2, 1.2, .3, 1));
          final glowCe = _seg(t, 2.2, 3.0);
          final pulseN =
              t > 1.6 ? 0.8 + 0.2 * (0.5 + 0.5 * math.sin((t - 1.6) * 5.2)) : 1.0;
          final shine = _seg(t, 3.0, 3.8, Curves.easeInOut);
          final wordV = _seg(t, 2.85, 3.45, const Cubic(.3, .7, .2, 1));
          final wordShine = _seg(t, 3.3, 3.95, Curves.easeInOut);
          final horizon = _seg(t, 3.0, 3.6);
          final tag = _seg(t, 3.3, 3.95);
          final loader = _seg(t, 0.1, 3.9, Curves.easeInOut);

          // Logo icon
          final car = Opacity(
            opacity: carAlpha.clamp(0.0, 1.0),
            child: Transform.scale(
              scale: 0.15 + 0.85 * carV,
              alignment: const Alignment(0, 0.46), // 73% down the frame
              child: _blur(Image.asset(_carPng), (1 - carV) * 10),
            ),
          );
          final nose = Opacity(
            opacity: nAlpha.clamp(0.0, 1.0),
            child: Transform.scale(
              scale: (3.4 - 2.4 * nV) * (1 + 0.035 * hit),
              child: _blur(Image.asset(_redPng), (1 - nV) * 14),
            ),
          );
          final eyes = Opacity(
            opacity: (eyeV * 1.5).clamp(0.0, 1.0),
            child: Transform(
              alignment: const Alignment(0, -0.092), // 45.4% down the frame
              transform: Matrix4.diagonal3Values(
                0.5 + 0.5 * eyeV,
                0.02 + 0.98 * eyeV,
                1,
              ),
              child: Image.asset(_eyesPng),
            ),
          );

          final mark = SizedBox(
            width: markW,
            child: AspectRatio(
              aspectRatio: _logoAspect,
              child: Stack(
                fit: StackFit.expand,
                clipBehavior: Clip.none,
                children: [
                  // red glow around N + horns (zooms with the N)
                  Opacity(
                    opacity: (nAlpha * pulseN).clamp(0.0, 1.0),
                    child: Transform.scale(
                      scale: 3.4 - 2.4 * nV,
                      child: Image.asset(_glowN),
                    ),
                  ),
                  // glow around car + eyes
                  Opacity(
                    opacity: glowCe.clamp(0.0, 1.0),
                    child: Image.asset(_glowCE),
                  ),
                  // 3D layers + light sweep
                  _sweep(
                    Stack(
                      fit: StackFit.expand,
                      clipBehavior: Clip.none,
                      children: [car, nose, eyes],
                    ),
                    shine,
                  ),
                ],
              ),
            ),
          );

          // Brand wordmark
          final word = Transform.translate(
            offset: Offset(0, (1 - wordV) * 8),
            child: ClipRect(
              child: Align(
                alignment: Alignment.centerLeft,
                widthFactor: wordV.clamp(0.0, 1.0),
                child: SizedBox(
                  width: wordW,
                  child: AspectRatio(
                    aspectRatio: _wordAspect,
                    child: Stack(
                      fit: StackFit.expand,
                      children: [
                        Image.asset(_wordGlow),
                        _sweep(Image.asset(_wordPng), wordShine),
                      ],
                    ),
                  ),
                ),
              ),
            ),
          );

          return Stack(
            alignment: Alignment.center,
            children: [
              // soft red light behind everything (dead-center on screen)
              Positioned.fill(
                child: DecoratedBox(
                  decoration: BoxDecoration(
                    gradient: RadialGradient(
                      center: Alignment.center,
                      radius: 0.78 * (1 + 0.06 * math.sin(t * 2.6)),
                      colors: [
                        Color.fromRGBO(224, 18, 26, 0.34 * glow),
                        Color.fromRGBO(224, 18, 26, 0.07 * glow),
                        const Color.fromRGBO(224, 18, 26, 0),
                      ],
                      stops: const [0, 0.4, 1],
                    ),
                  ),
                ),
              ),

              // speed streaks
              Positioned.fill(child: CustomPaint(painter: _StreakPainter(t))),

              // Centered 3D Logo + Wordmark + Tagline Block (Android & iOS)
              Positioned.fill(
                child: SafeArea(
                  child: Center(
                    child: Column(
                      mainAxisSize: MainAxisSize.min,
                      mainAxisAlignment: MainAxisAlignment.center,
                      crossAxisAlignment: CrossAxisAlignment.center,
                      children: [
                        mark,
                        const SizedBox(height: 4),
                        word,
                        const SizedBox(height: 6),
                        Opacity(
                          opacity: (tag * 0.9).clamp(0.0, 1.0),
                          child: Text(
                            'DRIVE • CONNECT • GROW',
                            style: TextStyle(
                              color: const Color(0xFFCFCFCF),
                              fontSize: 12.5,
                              fontWeight: FontWeight.w600,
                              letterSpacing: 8 - 4.5 * tag,
                              decoration: TextDecoration.none,
                            ),
                          ),
                        ),
                      ],
                    ),
                  ),
                ),
              ),

              // red horizon line
              Positioned(
                left: size.width * 0.12,
                right: size.width * 0.12,
                bottom: size.height * 0.14,
                child: Transform.scale(
                  scaleX: horizon,
                  child: Container(
                    height: 2,
                    decoration: const BoxDecoration(
                      gradient: LinearGradient(
                        colors: [Color(0x00E0121A), _red, Color(0x00E0121A)],
                      ),
                      boxShadow: [
                        BoxShadow(
                          color: Color.fromRGBO(224, 18, 26, 0.6),
                          blurRadius: 16,
                          spreadRadius: 2,
                        ),
                      ],
                    ),
                  ),
                ),
              ),

              // thin loading bar
              Positioned(
                bottom: size.height * 0.11,
                child: SizedBox(
                  width: 120,
                  height: 3,
                  child: ClipRRect(
                    borderRadius: BorderRadius.circular(3),
                    child: Stack(
                      children: [
                        const Positioned.fill(
                          child: ColoredBox(color: Color(0xFF1E1E1E)),
                        ),
                        Align(
                          alignment: Alignment.centerLeft,
                          child: FractionallySizedBox(
                            widthFactor: loader.clamp(0.0, 1.0),
                            child: const ColoredBox(color: _red),
                          ),
                        ),
                      ],
                    ),
                  ),
                ),
              ),
            ],
          );
        },
      ),
    );
  }
}

class _StreakPainter extends CustomPainter {
  _StreakPainter(this.t);

  final double t; // seconds

  static const _ys = [0.18, 0.27, 0.36, 0.62, 0.71, 0.80, 0.88];
  static const _lens = [0.50, 0.70, 0.40, 0.60, 0.45, 0.75, 0.55];
  static const _delays = [0.0, 0.08, 0.16, 0.04, 0.12, 0.20, 0.10];

  @override
  void paint(Canvas canvas, Size size) {
    for (var i = 0; i < _ys.length; i++) {
      final p = (t - _delays[i]) / 0.9;
      if (p <= 0 || p >= 1) continue;

      final fromLeft = i.isEven;
      final len = size.width * _lens[i];
      final travel = size.width + len;
      final eased = Curves.easeIn.transform(p);
      final left =
          fromLeft ? -len + travel * eased : size.width - travel * eased;
      final rect = Rect.fromLTWH(left, size.height * _ys[i], len, 2);
      final fade = math.sin(p * math.pi).clamp(0.0, 1.0);
      final head = Color.fromRGBO(224, 18, 26, fade);

      final paint = Paint()
        ..shader = LinearGradient(
          colors: fromLeft
              ? [const Color(0x00E0121A), head]
              : [head, const Color(0x00E0121A)],
        ).createShader(rect);

      canvas.drawRRect(
        RRect.fromRectAndRadius(rect, const Radius.circular(1)),
        paint,
      );
    }
  }

  @override
  bool shouldRepaint(_StreakPainter old) => old.t != t;
}
