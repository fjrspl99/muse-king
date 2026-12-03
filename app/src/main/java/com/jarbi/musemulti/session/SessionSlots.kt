package com.jarbi.musemulti.session

/**
 * One tiny subclass per slot. The manifest gives each its own process
 * (`:acc_01` … `:acc_10`); the base class reads the slot from the
 * intent, but the class itself is what the manifest (and the launcher)
 * addresses, so each slot needs its own.
 */
class Session01Activity : SessionActivity()
class Session02Activity : SessionActivity()
class Session03Activity : SessionActivity()
class Session04Activity : SessionActivity()
class Session05Activity : SessionActivity()
class Session06Activity : SessionActivity()
class Session07Activity : SessionActivity()
class Session08Activity : SessionActivity()
class Session09Activity : SessionActivity()
class Session10Activity : SessionActivity()
