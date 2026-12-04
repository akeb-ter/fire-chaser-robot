"""
Automated RC Car Fire Chaser - 48 x 65 Perfboard DIY Motherboard Generator
Generates a high-resolution (300 DPI) Dual-View assembly & soldering guide:
  - Left Panel : TOP VIEW (Component Placement + Top Insulated Jumpers JPR1..JPR10)
  - Right Panel: BOTTOM VIEW (Copper Solder Traces - Horizontally Mirrored C48..C1)

Board Configuration:
  - Grid: 48 Columns (C1..C48) x 65 Rows (R1..R65), 2.54mm pitch (~122 x 165 mm)
  - ESP32-WROOM-32 (38-Pin, 0.9" wide: C19 & C28, R21..R39) on two 19-pin female headers
  - Mounted On-Board:
      * 1000uF/16V Buffer Cap + External Buck Screw Terminals (J4/J5 for 5V Buck #1, J6/J7 for 7.4V Buck #2)
      * 5V Active Buzzer Module (3-pin)
      * Screw Terminals: J1 (3S Batt In), J2 (L298N Power), J3 (Pump 7.4V Out), J4-J7 (External Buck I/O)
      * Male Pin Headers: Flame L/C/R, MQ-2, Relay, Servo, L298N IN1-IN4

Outputs:
  - docs/perfboard_motherboard.png (300 DPI, white background)
  - docs/perfboard_motherboard.svg
"""

import os
import matplotlib.pyplot as plt
import matplotlib.patches as patches
from matplotlib.lines import Line2D


COLS = 48
ROWS = 65

C_BOARD_TOP = "#1E5E3A"       # Classic FR-4 perfboard green
C_BOARD_BOT = "#16462B"       # Darker underside FR-4
C_PAD = "#D8B25C"             # Gold/copper perfboard pad
C_HOLE = "#F5F7F5"            # Drilled hole

NET_COLORS = {
    "3S": "#B91C1C",          # Deep crimson: +3S (11.1-12.6V)
    "5V": "#EF4444",          # Bright red: +5.0V Regulated
    "7V4": "#9333EA",         # Purple: +7.4V Pump
    "3V3": "#EA580C",         # Orange: +3.3V
    "GND": "#111827",         # Charcoal black: GND
    "SIG_SENS": "#2563EB",    # Royal blue: Sensor signals
    "SIG_ACT": "#0D9488",     # Teal: Actuator / Motor signals
    "JPR": "#F59E0B",         # Amber/Yellow: Top insulated jumpers
}


def tx(c, mirror=False):
    return (COLS + 1 - c) if mirror else c


def col_letter(c):
    """1..26 -> A..Z, 27..48 -> A..V (matching 48-col physical perfboard silkscreen)."""
    if c <= 26:
        return chr(ord("A") + c - 1)
    return chr(ord("A") + (c - 27))


def setup_grid(ax, title, mirror=False):
    ax.set_aspect("equal")
    ax.set_xlim(-2.2, COLS + 3.2)
    ax.set_ylim(ROWS + 3.0, -2.5)  # R1 at top, R65 at bottom
    ax.axis("off")

    bg_color = C_BOARD_BOT if mirror else C_BOARD_TOP
    board = patches.FancyBboxPatch(
        (0.0, 0.0), COLS + 1.0, ROWS + 1.0,
        boxstyle="round,pad=0.35,rounding_size=0.8",
        facecolor=bg_color, edgecolor="#0F2E1C", linewidth=2.2, zorder=1
    )
    ax.add_patch(board)

    # Corner M3 mounting holes
    for mc, mr in [(1.5, 1.5), (COLS - 0.5, 1.5), (1.5, ROWS - 0.5), (COLS - 0.5, ROWS - 0.5)]:
        ax.add_patch(patches.Circle((mc, mr), 0.72, facecolor="#FFFFFF", edgecolor=C_PAD, linewidth=1.8, zorder=3))

    xs, ys = [], []
    for r in range(1, ROWS + 1):
        for c in range(1, COLS + 1):
            if (c in (1, 2, COLS - 1, COLS)) and (r in (1, 2, ROWS - 1, ROWS)):
                continue
            xs.append(c)
            ys.append(r)

    ax.scatter(xs, ys, s=26, color=C_PAD, edgecolors="#9A7B32", linewidths=0.35, zorder=2)
    ax.scatter(xs, ys, s=6, color=C_HOLE, zorder=2.5)

    # Every column labeled: A..Z (1..26) in dark slate, A..V (27..48) in navy blue
    for c in range(1, COLS + 1):
        px = tx(c, mirror)
        lbl = col_letter(c)
        c_col = "#1E293B" if c <= 26 else "#1D4ED8"
        ax.text(px, -0.95, lbl, ha="center", va="center", fontsize=6.2, fontweight="bold", color=c_col)
        ax.text(px, ROWS + 1.95, lbl, ha="center", va="center", fontsize=6.2, fontweight="bold", color=c_col)

    # Subtle divider tick between Z (col 26) and 2nd A (col 27)
    z_div_x = (tx(26, mirror) + tx(27, mirror)) / 2.0
    ax.plot([z_div_x, z_div_x], [-1.5, -0.35], color="#94A3B8", lw=1.0, zorder=2)
    ax.plot([z_div_x, z_div_x], [ROWS + 1.35, ROWS + 2.5], color="#94A3B8", lw=1.0, zorder=2)

    # Every row labeled: 1..65
    for r in range(1, ROWS + 1):
        ax.text(-1.1, r, str(r), ha="center", va="center", fontsize=5.8, fontweight="bold", color="#1E293B")
        ax.text(COLS + 2.1, r, str(r), ha="center", va="center", fontsize=5.8, fontweight="bold", color="#1E293B")

    ax.set_title(title, fontsize=12.5, fontweight="bold", color="#0F172A", pad=12)


def draw_rect(ax, c1, r1, c2, r2, facecolor, edgecolor="#FFFFFF", alpha=0.9, lw=1.4, ls="-", zorder=4, mirror=False):
    x1, x2 = tx(c1, mirror), tx(c2, mirror)
    xmin, xmax = min(x1, x2) - 0.55, max(x1, x2) + 0.55
    ymin, ymax = min(r1, r2) - 0.55, max(r1, r2) + 0.55
    rect = patches.FancyBboxPatch(
        (xmin, ymin), xmax - xmin, ymax - ymin,
        boxstyle="round,pad=0.05,rounding_size=0.25",
        facecolor=facecolor, edgecolor=edgecolor, linewidth=lw, linestyle=ls, alpha=alpha, zorder=zorder
    )
    ax.add_patch(rect)
    return (xmin + xmax) / 2.0, (ymin + ymax) / 2.0


def draw_pin_dots(ax, coords, color="#111827", size=44, zorder=6, mirror=False):
    xs = [tx(c, mirror) for c, _ in coords]
    ys = [r for _, r in coords]
    ax.scatter(xs, ys, s=size, color=color, edgecolors="#FFFFFF", linewidths=0.7, zorder=zorder)


def draw_bottom_trace(ax, pts, net_key, lw=2.8, mirror=False):
    """
    On Bottom View (mirror=True): drawn bright and opaque with white outline.
    On Top View (mirror=False): drawn subtly underneath components as a 22% X-ray guide
    so Top View labels & JPR jumpers stay crisp and legible.
    """
    xs = [tx(c, mirror) for c, _ in pts]
    ys = [r for _, r in pts]
    col = NET_COLORS[net_key]
    if mirror:
        ax.plot(xs, ys, color="#FFFFFF", linewidth=lw + 1.8, solid_capstyle="round", solid_joinstyle="round", alpha=0.82, zorder=5.0)
        ax.plot(xs, ys, color=col, linewidth=lw, solid_capstyle="round", solid_joinstyle="round", zorder=5.2)
        ax.scatter([xs[0], xs[-1]], [ys[0], ys[-1]], s=36, color=col, edgecolors="#FFFFFF", linewidths=0.7, zorder=5.4)
    else:
        ax.plot(xs, ys, color=col, linewidth=lw * 0.75, solid_capstyle="round", solid_joinstyle="round", alpha=0.26, zorder=3.2)


def draw_top_jumper(ax, pts, net_key, label=None, label_offset=(0, -0.55), mirror=False):
    xs = [tx(c, mirror) for c, _ in pts]
    ys = [r for _, r in pts]
    col = NET_COLORS[net_key]
    if mirror:
        ax.plot(xs, ys, color="#FEF08A", linewidth=1.4, linestyle=":", alpha=0.50, zorder=4.2)
    else:
        ax.plot(xs, ys, color="#FEF08A", linewidth=4.2, solid_capstyle="round", alpha=0.92, zorder=7.0)
        ax.plot(xs, ys, color=col, linewidth=2.2, linestyle="--", solid_capstyle="round", zorder=7.2)
        ax.scatter([xs[0], xs[-1]], [ys[0], ys[-1]], s=38, color=col, edgecolors="#FEF08A", linewidths=1.0, zorder=7.4)
        if label:
            mx = sum(xs) / len(xs) + label_offset[0]
            my = sum(ys) / len(ys) + label_offset[1]
            ax.text(mx, my, label, ha="center", va="center", fontsize=6.0, fontweight="bold",
                    color="#FEF08A", bbox=dict(boxstyle="round,pad=0.14", fc="#0F172A", ec="#FEF08A", lw=0.6, alpha=0.92), zorder=8.2)


def pill_label(ax, x, y, text, ha="center", va="center", fontsize=6.4, color="#FEF08A", bg="#0F172A", ec="none", zorder=8.0):
    ax.text(x, y, text, ha=ha, va=va, fontsize=fontsize, fontweight="bold", color=color,
            bbox=dict(boxstyle="round,pad=0.16", fc=bg, ec=ec, lw=0.6, alpha=0.88), zorder=zorder)


def render_board_content(ax, mirror=False):
    alpha_comp = 0.16 if mirror else 0.93
    edge_comp = "#64748B" if mirror else "#FFFFFF"

    # =========================================================================
    # A. TOP POWER SECTION (R3 .. R13)
    # =========================================================================
    # J1: 3S Battery In Screw Terminal (Col D, Rows 6 & 8)
    cx, cy = draw_rect(ax, 3, 5, 5, 9, "#15803D", edge_comp, alpha_comp, zorder=4, mirror=mirror)
    draw_pin_dots(ax, [(4, 6), (4, 8)], "#FBBF24", mirror=mirror)
    if not mirror:
        pill_label(ax, cx, 11.1, "J1: 3S BATT IN\n(D6:+3S | D8:GND)", fontsize=6.2, color="#FFFFFF", bg="#14532D", ec="#4ADE80")
    else:
        ax.text(cx, 7.0, "J1", ha="center", va="center", fontsize=7.0, fontweight="bold", color="#94A3B8", zorder=7)

    # J4: External Buck #1 Power Tap (+3S Out -> Ext Buck #1 IN) at Col H (C8), R5 & R7
    cx, cy = draw_rect(ax, 7, 4, 9, 8, "#15803D", edge_comp, alpha_comp, zorder=4, mirror=mirror)
    draw_pin_dots(ax, [(8, 5), (8, 7)], "#FBBF24", mirror=mirror)
    if not mirror:
        pill_label(ax, cx + 1.4, 9.8, "J4: TO EXT BUCK #1\n(H5:+3S | H7:GND)", fontsize=5.8, color="#FFFFFF", bg="#1E3A8A", ec="#60A5FA")
    else:
        ax.text(cx, 6.0, "J4", ha="center", va="center", fontsize=6.5, fontweight="bold", color="#94A3B8", zorder=4.5)

    # J5: External Buck #1 Regulated Return (Ext Buck #1 OUT -> +5.0V IN) at Col X (C24), R5 & R7
    cx, cy = draw_rect(ax, 23, 4, 24.6, 8, "#15803D", edge_comp, alpha_comp, zorder=4, mirror=mirror)
    draw_pin_dots(ax, [(24, 5), (24, 7)], "#FBBF24", mirror=mirror)
    if not mirror:
        pill_label(ax, cx - 2.3, 9.8, "J5: EXT BUCK #1 IN\n(X5:+5.0V | X7:GND)", fontsize=5.8, color="#FFFFFF", bg="#991B1B", ec="#FCA5A5")
    else:
        ax.text(cx, 6.0, "J5", ha="center", va="center", fontsize=6.5, fontweight="bold", color="#94A3B8", zorder=4.5)

    # 1000uF / 16V Electrolytic Buffer Cap: Z, 5 (+) & 7 (-)
    cx, cy = draw_rect(ax, 25.4, 4.4, 26.6, 7.6, "#111827", "#D1D5DB", alpha_comp, lw=1.2, zorder=4.5, mirror=mirror)
    draw_pin_dots(ax, [(26, 5), (26, 7)], "#D1D5DB", size=40, mirror=mirror)
    if not mirror:
        pill_label(ax, tx(26.2, mirror), 9.6, "1000uF\n16V", fontsize=5.8, color="#FEF08A", bg="#111827")

    # J6: External Buck #2 Power Tap (+3S Out -> Ext Buck #2 IN) at Col B' (C28), R5 & R7
    cx, cy = draw_rect(ax, 27.4, 4, 29, 8, "#15803D", edge_comp, alpha_comp, zorder=4, mirror=mirror)
    draw_pin_dots(ax, [(28, 5), (28, 7)], "#FBBF24", mirror=mirror)
    if not mirror:
        pill_label(ax, cx + 2.3, 9.8, "J6: TO EXT BUCK #2\n(B'5:+3S | B'7:GND)", fontsize=5.8, color="#FFFFFF", bg="#1E3A8A", ec="#60A5FA")
    else:
        ax.text(cx, 6.0, "J6", ha="center", va="center", fontsize=6.5, fontweight="bold", color="#94A3B8", zorder=4.5)

    # J7: External Buck #2 Regulated Return (Ext Buck #2 OUT -> +7.4V IN) at Col R' (C44), R5 & R7
    cx, cy = draw_rect(ax, 43, 4, 45, 8, "#15803D", edge_comp, alpha_comp, zorder=4, mirror=mirror)
    draw_pin_dots(ax, [(44, 5), (44, 7)], "#FBBF24", mirror=mirror)
    if not mirror:
        pill_label(ax, cx - 1.6, 9.8, "J7: EXT BUCK #2 IN\n(R'5:+7.4V | R'7:GND)", fontsize=5.8, color="#E9D5FF", bg="#581C87", ec="#C084FC")
    else:
        ax.text(cx, 6.0, "J7", ha="center", va="center", fontsize=6.5, fontweight="bold", color="#94A3B8", zorder=4.5)

    # =========================================================================
    # B. 38-PIN ESP32 SOCKET (C19 & C28, R21..R39 -> 0.9" span = 10-hole width)
    # =========================================================================
    draw_rect(ax, 18.4, 20.4, 28.6, 39.6, "#0F172A", "#38BDF8", alpha=0.14 if mirror else 0.85, lw=1.8, zorder=4, mirror=mirror)
    draw_rect(ax, 19, 21, 19, 39, "#1F2937", "#FBBF24", alpha=0.25 if mirror else 0.96, lw=1.0, zorder=4.3, mirror=mirror)
    draw_rect(ax, 28, 21, 28, 39, "#1F2937", "#FBBF24", alpha=0.25 if mirror else 0.96, lw=1.0, zorder=4.3, mirror=mirror)

    esp_l_pins = [
        (21, "1:3V3*"), (22, "2:EN"), (23, "3:36"), (24, "4:39"),
        (25, "5:34*"), (26, "6:35*"), (27, "7:32*"), (28, "8:33*"),
        (29, "9:25*"), (30, "10:26"), (31, "11:27*"), (32, "12:14"),
        (33, "13:12"), (34, "14:GND*"), (35, "15:13"), (36, "16:SD2"),
        (37, "17:SD3"), (38, "18:CMD"), (39, "19:5V*")
    ]
    esp_r_pins = [
        (21, "38:GND*"), (22, "37:23*"), (23, "36:22*"), (24, "35:TX0"),
        (25, "34:RX0"), (26, "33:21*"), (27, "32:19"), (28, "31:18*"),
        (29, "30:5"), (30, "29:17*"), (31, "28:16*"), (32, "27:4"),
        (33, "26:0"), (34, "25:2"), (35, "24:15"), (36, "23:SD1"),
        (37, "22:SD0"), (38, "21:CLK"), (39, "20:GND*")
    ]

    draw_pin_dots(ax, [(19, r) for r, _ in esp_l_pins] + [(28, r) for r, _ in esp_r_pins], "#FACC15", size=34, zorder=6, mirror=mirror)

    if not mirror:
        ax.text(tx(23.5, mirror), 21.6, "[ USB TOP ]", ha="center", va="center", fontsize=6.3, fontweight="bold", color="#38BDF8", zorder=7)
        ax.text(tx(23.5, mirror), 30.0, "ESP32\n38-Pin\nSocket\n\nCol S & B'\nRow 21..39",
                ha="center", va="center", fontsize=6.4, fontweight="bold", color="#E2E8F0", zorder=7)
        for r, lbl in esp_l_pins:
            col_txt = "#FEF08A" if "*" in lbl else "#94A3B8"
            ax.text(tx(19, mirror) + 0.52, r, lbl, ha="left", va="center", fontsize=5.2, fontweight="bold", color=col_txt, zorder=7)
        for r, lbl in esp_r_pins:
            col_txt = "#FEF08A" if "*" in lbl else "#94A3B8"
            ax.text(tx(28, mirror) - 0.52, r, lbl, ha="right", va="center", fontsize=5.2, fontweight="bold", color=col_txt, zorder=7)
    else:
        ax.text(tx(23.5, mirror), 27.5, "ESP32\n38-Pin\n(Mirrored)", ha="center", va="center", fontsize=6.5, fontweight="bold", color="#94A3B8", zorder=4.5)

    # =========================================================================
    # C. LEFT SENSOR HEADERS (Col I, R24..R39)
    # =========================================================================
    left_headers = [
        ("H1: FLAME L", 9, [24, 25, 26], ["3V3", "GND", "IO34"]),
        ("H2: FLAME C", 9, [28, 29, 30], ["3V3", "GND", "IO35"]),
        ("H3: FLAME R", 9, [32, 33, 34], ["3V3", "GND", "IO32"]),
        ("H4: MQ-2", 9, [37, 38, 39], ["+5V", "GND", "IO33"]),
        ("H5: FLAME CLOSE", 9, [41, 42, 43], ["3V3", "GND", "IO25"]),
    ]
    for title, col, rows_list, pin_lbls in left_headers:
        draw_rect(ax, col, rows_list[0], col, rows_list[-1], "#0F766E", edge_comp, alpha_comp, lw=1.1, zorder=4.3, mirror=mirror)
        draw_pin_dots(ax, [(col, r) for r in rows_list], "#FBBF24", size=38, mirror=mirror)
        if not mirror:
            pill_label(ax, tx(col, mirror) - 1.1, (rows_list[0] + rows_list[-1]) / 2.0, title,
                       ha="right", fontsize=6.0, color="#FEF08A", bg="#0F172A")
            for r, pl in zip(rows_list, pin_lbls):
                ax.text(tx(col, mirror) + 0.65, r, pl, ha="left", va="center", fontsize=5.3, fontweight="bold", color="#FFFFFF", zorder=7)
        else:
            ax.text(tx(col, mirror) - 0.9, (rows_list[0] + rows_list[-1]) / 2.0, title.split(":")[0],
                    ha="left", va="center", fontsize=5.6, fontweight="bold", color="#94A3B8", zorder=4.5)

    # =========================================================================
    # D. RIGHT ACTUATOR HEADERS, BUZZER & POWER TERMINALS (C35..C45)
    # =========================================================================
    right_headers = [
        ("H6: 5V RELAY", 35, [21, 22, 23], ["GND", "+5V", "IO23"]),
        ("BZ1: 5V BUZZER", 35, [25, 26, 27], ["GND", "+5V", "IO22"]),
        ("H7: SG90 SERVO", 35, [29, 30, 31], ["GND", "+5V", "IO21"]),
        ("H8: L298N SIG", 35, [34, 35, 36, 37], ["IN4", "IN3", "IN2", "IN1"]),
    ]
    for title, col, rows_list, pin_lbls in right_headers:
        w_end = col + 3 if "BZ1" in title else col
        fill_c = "#991B1B" if "BZ1" in title else "#0F766E"
        draw_rect(ax, col, rows_list[0], w_end, rows_list[-1], fill_c, edge_comp, alpha_comp, lw=1.1, zorder=4.3, mirror=mirror)
        draw_pin_dots(ax, [(col, r) for r in rows_list], "#FBBF24", size=38, mirror=mirror)
        if not mirror:
            pill_label(ax, tx(w_end, mirror) + 1.0, (rows_list[0] + rows_list[-1]) / 2.0, title,
                       ha="left", fontsize=6.0, color="#FEF08A", bg="#0F172A")
            for r, pl in zip(rows_list, pin_lbls):
                ax.text(tx(col, mirror) - 0.65, r, pl, ha="right", va="center", fontsize=5.3, fontweight="bold", color="#FFFFFF", zorder=7)
        else:
            ax.text(tx(w_end, mirror) + 0.9, (rows_list[0] + rows_list[-1]) / 2.0, title.split(":")[0],
                    ha="right", va="center", fontsize=5.6, fontweight="bold", color="#94A3B8", zorder=4.5)

    # J3: Pump 7.4V Screw Terminal (Col S', Rows 17 & 19)
    cx, cy = draw_rect(ax, 44, 16, 46, 20, "#15803D", edge_comp, alpha_comp, zorder=4, mirror=mirror)
    draw_pin_dots(ax, [(45, 17), (45, 19)], "#FBBF24", mirror=mirror)
    if not mirror:
        pill_label(ax, cx, 14.3, "J3: PUMP 7.4V\n(S'17:+7.4 | S'19:GND)", fontsize=5.8, color="#E9D5FF", bg="#3B0764", ec="#C084FC")
    else:
        ax.text(cx, 18.0, "J3", ha="center", va="center", fontsize=6.8, fontweight="bold", color="#94A3B8", zorder=4.5)

    # J2: L298N Power Screw Terminal (Col M', Rows 46, 48, 50: +5V, GND, +3S)
    cx, cy = draw_rect(ax, 38, 45, 40, 51, "#15803D", edge_comp, alpha_comp, zorder=4, mirror=mirror)
    draw_pin_dots(ax, [(39, 46), (39, 48), (39, 50)], "#FBBF24", mirror=mirror)
    if not mirror:
        pill_label(ax, cx, 53.3, "J2: L298N PWR\n(M'46:+5V | M'48:GND | M'50:+3S)", fontsize=5.9, color="#FFFFFF", bg="#14532D", ec="#4ADE80")
    else:
        ax.text(cx, 48.0, "J2", ha="center", va="center", fontsize=6.8, fontweight="bold", color="#94A3B8", zorder=4.5)

    # =========================================================================
    # E. COPPER TRACES (BOTTOM SOLDER SIDE) + MINIMAL TOP INSULATED JUMPERS
    # =========================================================================
    # 1. +3S Battery Bus (R3 top rail + outer drop on C47 down to J2 at R50)
    draw_bottom_trace(ax, [(4, 6), (4, 3), (47, 3), (47, 50), (39, 50)], "3S", lw=3.0, mirror=mirror)
    draw_bottom_trace(ax, [(8, 3), (8, 5)], "3S", lw=2.8, mirror=mirror)
    draw_bottom_trace(ax, [(28, 3), (28, 5)], "3S", lw=2.8, mirror=mirror)

    # 2. Main GND Bus (R12 horizontal + outer drops + under-ESP32 tie)
    draw_bottom_trace(ax, [(4, 8), (4, 12), (44, 12)], "GND", lw=3.0, mirror=mirror)
    draw_bottom_trace(ax, [(8, 7), (8, 12)], "GND", lw=2.6, mirror=mirror)
    draw_bottom_trace(ax, [(24, 7), (24, 12)], "GND", lw=2.6, mirror=mirror)
    draw_bottom_trace(ax, [(26, 7), (26, 12)], "GND", lw=2.4, mirror=mirror)
    draw_bottom_trace(ax, [(28, 7), (28, 12)], "GND", lw=2.6, mirror=mirror)
    draw_bottom_trace(ax, [(44, 7), (44, 12)], "GND", lw=2.6, mirror=mirror)

    # Left GND vertical bus (Col F, R12..R42) + H1..H5 GNDs
    draw_bottom_trace(ax, [(6, 12), (6, 42)], "GND", lw=2.6, mirror=mirror)
    for gr in [25, 29, 33, 38, 42]:
        draw_bottom_trace(ax, [(6, gr), (9, gr)], "GND", lw=2.2, mirror=mirror)

    # Right GND vertical bus (C41, R12..R48) + J3, H6, BZ1, H7, J2 GNDs
    draw_bottom_trace(ax, [(41, 12), (41, 48), (39, 48)], "GND", lw=2.6, mirror=mirror)
    draw_bottom_trace(ax, [(41, 19), (45, 19)], "GND", lw=2.2, mirror=mirror)
    for gr in [21, 25, 29]:
        draw_bottom_trace(ax, [(41, gr), (35, gr)], "GND", lw=2.2, mirror=mirror)

    # ESP32 GND pins tied cleanly to GND buses
    draw_bottom_trace(ax, [(19, 34), (23, 34), (23, 12)], "GND", lw=2.4, mirror=mirror)
    draw_bottom_trace(ax, [(28, 21), (29, 21), (29, 12)], "GND", lw=2.4, mirror=mirror)
    draw_bottom_trace(ax, [(28, 39), (28, 43), (41, 43)], "GND", lw=2.4, mirror=mirror)

    # 3. +5.0V Bus (R15 horizontal + Buck #1 OUT+ + top-side insulated jumper over R12 GND)
    draw_bottom_trace(ax, [(24, 5), (26, 5)], "5V", lw=2.8, mirror=mirror)
    draw_top_jumper(ax, [(25, 5), (25, 15)], "5V", label="JPR1", label_offset=(0.0, 3.6), mirror=mirror)
    draw_bottom_trace(ax, [(2, 15), (43, 15)], "5V", lw=2.8, mirror=mirror)

    # ESP32 Pin 19 (5V/VIN) under ESP32 at C21 straight up to R15 +5V Bus
    draw_bottom_trace(ax, [(19, 39), (21, 39), (21, 15)], "5V", lw=2.6, mirror=mirror)

    # Left +5.0V vertical bus (Col B, R15..R37) + insulated hop over Col F GND into H4 (MQ-2)
    draw_bottom_trace(ax, [(2, 15), (2, 37)], "5V", lw=2.6, mirror=mirror)
    draw_top_jumper(ax, [(2, 37), (9, 37)], "5V", label="JPR2", label_offset=(0.0, -0.75), mirror=mirror)

    # Right +5.0V vertical bus (C43, R15..R46) + insulated hops over C41 GND into H6, BZ1, H7, J2
    draw_bottom_trace(ax, [(43, 15), (43, 46)], "5V", lw=2.6, mirror=mirror)
    draw_top_jumper(ax, [(43, 22), (35, 22)], "5V", label="JPR4", label_offset=(2.2, -0.75), mirror=mirror)
    draw_top_jumper(ax, [(43, 26), (35, 26)], "5V", label="JPR5", label_offset=(2.2, -0.75), mirror=mirror)
    draw_top_jumper(ax, [(43, 30), (35, 30)], "5V", label="JPR6", label_offset=(2.2, -0.75), mirror=mirror)
    draw_top_jumper(ax, [(43, 46), (39, 46)], "5V", label="JPR7", label_offset=(0.0, -0.75), mirror=mirror)

    # 4. +7.4V Dedicated Pump Bus (Buck #2 OUT+ -> J3)
    draw_bottom_trace(ax, [(44, 5), (45, 5), (45, 17)], "7V4", lw=2.8, mirror=mirror)

    # 5. +3.3V Flame Power Bus (ESP32 Pin 1 C19,R21 -> R19 -> C4 -> Flame L/C/R + Close)
    draw_bottom_trace(ax, [(19, 21), (19, 19), (4, 19), (4, 41)], "3V3", lw=2.4, mirror=mirror)
    draw_top_jumper(ax, [(4, 24), (9, 24)], "3V3", label="JPR8", label_offset=(0.0, -0.75), mirror=mirror)
    draw_top_jumper(ax, [(4, 28), (9, 28)], "3V3", label="JPR9", label_offset=(0.0, -0.75), mirror=mirror)
    draw_top_jumper(ax, [(4, 32), (9, 32)], "3V3", label="JPR10", label_offset=(0.0, -0.75), mirror=mirror)
    draw_top_jumper(ax, [(4, 41), (9, 41)], "3V3", label="JPR11", label_offset=(0.0, -0.75), mirror=mirror)

    # 6. Sensor Signals (Left Side - 100% Planar Bottom Copper Traces)
    draw_bottom_trace(ax, [(19, 25), (16, 25), (16, 26), (9, 26)], "SIG_SENS", lw=2.2, mirror=mirror)
    draw_bottom_trace(ax, [(19, 26), (15, 26), (15, 30), (9, 30)], "SIG_SENS", lw=2.2, mirror=mirror)
    draw_bottom_trace(ax, [(19, 27), (14, 27), (14, 34), (9, 34)], "SIG_SENS", lw=2.2, mirror=mirror)
    draw_bottom_trace(ax, [(19, 28), (13, 28), (13, 39), (9, 39)], "SIG_SENS", lw=2.2, mirror=mirror)
    draw_bottom_trace(ax, [(19, 29), (16, 29), (16, 43), (9, 43)], "SIG_SENS", lw=2.2, mirror=mirror)

    # 7. Actuator & L298N Signals (Right Side - 100% Planar Bottom Copper Traces)
    draw_bottom_trace(ax, [(28, 22), (33, 22), (33, 23), (35, 23)], "SIG_ACT", lw=2.2, mirror=mirror)
    draw_bottom_trace(ax, [(28, 23), (32, 23), (32, 27), (35, 27)], "SIG_ACT", lw=2.2, mirror=mirror)
    draw_bottom_trace(ax, [(28, 26), (31, 26), (31, 31), (35, 31)], "SIG_ACT", lw=2.2, mirror=mirror)
    draw_bottom_trace(ax, [(28, 28), (30, 28), (30, 34), (35, 34)], "SIG_ACT", lw=2.2, mirror=mirror)
    draw_bottom_trace(ax, [(28, 30), (31, 30), (31, 35), (35, 35)], "SIG_ACT", lw=2.2, mirror=mirror)
    draw_bottom_trace(ax, [(28, 31), (32, 31), (32, 36), (35, 36)], "SIG_ACT", lw=2.2, mirror=mirror)
    draw_bottom_trace(ax, [(19, 31), (17, 31), (17, 41), (33, 41), (33, 37), (35, 37)], "SIG_ACT", lw=2.2, mirror=mirror)

    # Bottom-board assembly notes inside empty bottom space (R57..R63)
    note_txt = (
        "SOLDERING & BUILD NOTES (48 x 65 Perfboard: Cols A..Z, A'..V' | Rows 1..65)\n"
        "• External Bucks: Wire J4->Ext Buck #1 IN, Ext Buck #1 OUT->J5 (5.00V), J6->Ext Buck #2 IN, Ext Buck #2 OUT->J7 (7.40V)\n"
        "• Solid lines (Right Panel) = Bottom Copper Solder Tracks; Dashed yellow (JPR1..JPR10) = Short Top-Side Insulated Jumpers\n"
        "• Socket ESP32 on 2x 19-Pin Female Headers (Col S & B', Rows 21..39, 0.9\" width); test-fit first!\n"
        "• Calibrate External Buck #1 (5.00V) & Buck #2 (7.40V) with a multimeter BEFORE connecting J5 / inserting ESP32"
        if not mirror else
        "MIRRORED BOTTOM COPPER VIEW (Flipped Left-to-Right: Col V' Left .. Col A Right)\n"
        "• Solder directly from this view when looking at the copper side of the perfboard!\n"
        "• Faint dotted lines mark where Top-Side Insulated Jumpers (JPR1..JPR10) bridge over\n"
        "• Double-check Col U (+5V) & Col W (GND) under the ESP32 header area before soldering"
    )
    ax.text(tx(24.5, mirror), 60.0, note_txt, ha="center", va="center", fontsize=6.9, fontweight="bold",
            color="#FFFFFF", bbox=dict(boxstyle="round,pad=0.45", fc="#0F172A", ec="#64748B", lw=1.2, alpha=0.90), zorder=8)


def create_perfboard_layout():
    os.makedirs("docs", exist_ok=True)

    fig, (ax_top, ax_bot) = plt.subplots(1, 2, figsize=(22, 16.5), dpi=300, facecolor="#FFFFFF")
    plt.subplots_adjust(left=0.02, right=0.98, top=0.90, bottom=0.07, wspace=0.06)

    setup_grid(ax_top, "TOP VIEW — COMPONENT PLACEMENT & TOP JUMPERS (Cols A..Z, A..V Left -> Right)", mirror=False)
    setup_grid(ax_bot, "BOTTOM VIEW — SOLDER TRACES MIRRORED (Cols V..A, Z..A Left -> Right)", mirror=True)

    render_board_content(ax_top, mirror=False)
    render_board_content(ax_bot, mirror=True)

    fig.suptitle(
        "AUTOMATED RC CAR FIRE CHASER — DIY 48 × 65 PERFBOARD MOTHERBOARD LAYOUT (2.54 mm PITCH)\n"
        "ESP32-WROOM-32 (38-Pin Socket) + External Buck Screw Terminals (J4–J7) + 1000µF Cap + 5V Buzzer + Off-Board Breakouts",
        fontsize=14.5, fontweight="bold", color="#1E3A8A", y=0.97
    )

    legend_items = [
        Line2D([0], [0], color=NET_COLORS["3S"], lw=3.2, label="+3S Battery (11.1–12.6V)"),
        Line2D([0], [0], color=NET_COLORS["5V"], lw=3.2, label="+5.0V Regulated Logic"),
        Line2D([0], [0], color=NET_COLORS["7V4"], lw=3.2, label="+7.4V Dedicated Pump"),
        Line2D([0], [0], color=NET_COLORS["3V3"], lw=3.0, label="+3.3V Flame VCC"),
        Line2D([0], [0], color=NET_COLORS["GND"], lw=3.2, label="Common GND"),
        Line2D([0], [0], color=NET_COLORS["SIG_SENS"], lw=2.8, label="Sensor Signals (ADC1 Flame & MQ-2)"),
        Line2D([0], [0], color=NET_COLORS["SIG_ACT"], lw=2.8, label="Actuator / L298N IN1–IN4"),
        Line2D([0], [0], color=NET_COLORS["JPR"], lw=3.2, ls="--", label="Top-Side Insulated Jumper (JPR)"),
    ]
    fig.legend(handles=legend_items, loc="lower center", ncol=4, frameon=True,
               facecolor="#F8FAFC", edgecolor="#CBD5E1", fontsize=9.5, bbox_to_anchor=(0.5, 0.008))

    png_path = os.path.join("docs", "perfboard_motherboard.png")
    svg_path = os.path.join("docs", "perfboard_motherboard.svg")
    tmp_png = "D:/Arduino15/tmp/perfboard_motherboard.png" if os.path.isdir("D:/Arduino15/tmp") else os.path.join("docs", "_tmp_perfboard.png")
    tmp_svg = "D:/Arduino15/tmp/perfboard_motherboard.svg" if os.path.isdir("D:/Arduino15/tmp") else os.path.join("docs", "_tmp_perfboard.svg")
    fig.savefig(tmp_png, dpi=300, facecolor="#FFFFFF", transparent=False)
    fig.savefig(tmp_svg, facecolor="#FFFFFF", transparent=False)
    plt.close(fig)
    import shutil
    shutil.copyfile(tmp_png, png_path)
    shutil.copyfile(tmp_svg, svg_path)
    os.remove(tmp_png)
    os.remove(tmp_svg)
    print(f"Perfboard motherboard layout generated:\n - {png_path}\n - {svg_path}")


if __name__ == "__main__":
    create_perfboard_layout()
