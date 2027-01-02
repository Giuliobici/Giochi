package chibeve.game.domain.rules

import java.security.SecureRandom

// Where every random choice of a round comes from: a shuffle, a card, a bomb's fuse.
internal val dice = SecureRandom()
