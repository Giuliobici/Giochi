package chibeve.lobby.web

/** a command whose body is not application/json */
internal class UnsupportedBody : BodyRefusal("lobby.unsupported-body", "Formato richiesta non valido.")
