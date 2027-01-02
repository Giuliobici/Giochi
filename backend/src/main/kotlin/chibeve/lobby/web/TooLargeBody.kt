package chibeve.lobby.web

/** a command whose body is over 8 KiB */
internal class TooLargeBody : BodyRefusal("lobby.body-too-large", "Richiesta troppo grande.")
