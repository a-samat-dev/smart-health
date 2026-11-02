import 'dart:typed_data';

import 'package:flutter/material.dart';

import '../theme.dart';
import '../utils/profile_pictures.dart';

/// A user's round profile picture, or their initials while it loads and when they have none. Decorative: the
/// user's name is always written next to it.
class Avatar extends StatefulWidget {
  const Avatar({super.key, required this.userId, required this.name, this.size = 44});

  final String userId;

  /// Such as "Aigerim Nurlanova"; the initials come from its first two words.
  final String name;
  final double size;

  @override
  State<Avatar> createState() => _AvatarState();
}

class _AvatarState extends State<Avatar> {
  late Future<Uint8List?> _picture;

  @override
  void initState() {
    super.initState();
    _picture = loadProfilePicture(widget.userId);
  }

  @override
  void didUpdateWidget(Avatar oldWidget) {
    super.didUpdateWidget(oldWidget);
    if (oldWidget.userId != widget.userId) {
      _picture = loadProfilePicture(widget.userId);
    }
  }

  @override
  Widget build(BuildContext context) {
    final initials = widget.name.split(' ').where((word) => word.isNotEmpty).take(2).map((word) => word[0]).join();
    return ExcludeSemantics(
      child: FutureBuilder<Uint8List?>(
        future: _picture,
        builder: (context, snapshot) => CircleAvatar(
          radius: widget.size / 2,
          backgroundColor: AppColors.primarySoft,
          foregroundImage: snapshot.data == null ? null : MemoryImage(snapshot.data!),
          child: Text(initials.toUpperCase(),
              style: TextStyle(color: AppColors.primary, fontWeight: FontWeight.w700, fontSize: widget.size * 0.36)),
        ),
      ),
    );
  }
}
