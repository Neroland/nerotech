"""Factory sounds: an Assembly Station robot lays a block.

``recipe(k, rng)``: ``k`` is the synthesis kit (gen_sounds), ``rng`` is seeded from the event id.
"""


def lay_block(k, rng):
    """Robot lays a block: a short servo chirp, then a soft clunk with a little ring."""
    servo = k.env(k.osc("tri", (520.0, 880.0), 0.09), [(0.0, 0.0), (0.2, 0.5), (0.8, 0.4), (1.0, 0.0)])
    thump = k.env(k.sine((190.0, 90.0), 0.16), [(0.0, 0.0), (0.04, 1.0), (1.0, 0.0)])
    click = k.env(k.bandpass(k.noise(rng, 0.05), 1200.0, 5200.0), [(0.0, 0.0), (0.05, 0.6), (1.0, 0.0)])
    ring = k.env(k.sine(1320.0, 0.2), [(0.0, 0.0), (0.03, 0.12), (1.0, 0.0)])
    return k.concat(k.gain(servo, 0.35), k.mix(thump, click, ring))


SOUNDS = [
    ("assembly_station.place", lay_block, {"subtitle": "Robot lays a block"}),
]
