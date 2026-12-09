# Compose and AndroidX ship their own keep rules.

# The llama.cpp bridge: native code finds these by name (JNI symbols are
# Java_com_owlex_ai_llm_LlamaNative_*, and the callback's onPiece is looked up with
# GetMethodID), so R8 must not rename or remove them.
-keep class com.owlex.ai.llm.LlamaNative { *; }
-keep interface com.owlex.ai.llm.LlamaNative$PieceCallback { *; }
-keep class * implements com.owlex.ai.llm.LlamaNative$PieceCallback { *; }

# Termux terminal: termux.c's JNI symbols are Java_com_termux_terminal_JNI_*.
-keep class com.termux.terminal.JNI { *; }
