package com.chessplatform.cip.repertoire;

import java.util.List;

public record RepertoireDefinition(
		String name,
		PlayerSide playerSide,
		List<String> lines
) {
}