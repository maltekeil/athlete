"""Reproduce the two synthetic reference values in DfaTest.kt, Python 3.10+."""

from itertools import accumulate
from math import log, sin, sqrt
from statistics import fmean, linear_regression


def trend(rr):
    """Solve the dense normal equations with pivoted Gaussian elimination."""
    n = len(rr)
    a = [[float(i == j) for j in range(n)] + [rr[i]] for i in range(n)]
    for k in range(n - 2):
        for i, wi in enumerate([1, -2, 1]):
            for j, wj in enumerate([1, -2, 1]):
                a[k + i][k + j] += 500**2 * wi * wj
    for i in range(n):
        best = max(range(i, n), key=lambda k: abs(a[k][i]))
        a[i], a[best] = a[best], a[i]
        for j in range(i + 1, n):
            factor = a[j][i] / a[i][i]
            for k in range(i, n + 1):
                a[j][k] -= factor * a[i][k]
    solution = [0.0] * n
    for i in reversed(range(n)):
        rhs = a[i][-1] - sum(a[i][j] * solution[j] for j in range(i + 1, n))
        solution[i] = rhs / a[i][i]
    return solution


def exponent(rr):
    residual = [r - t for r, t in zip(rr, trend(rr))]
    profile = list(accumulate(r - fmean(residual) for r in residual))
    scales, fluctuations = [], []
    for size in range(4, 17):
        errors = []
        for series in (profile, profile[::-1]):
            for start in range(0, len(rr) - size + 1, size):
                box = series[start:start + size]
                slope, intercept = linear_regression(range(size), box)
                errors.extend((y - slope * x - intercept)**2 for x, y in enumerate(box))
        scales.append(log(size))
        fluctuations.append(log(sqrt(fmean(errors))))
    return linear_regression(scales, fluctuations).slope


if __name__ == "__main__":
    ticks = [512 + ((17 * i + i * i % 97) % 11 - 5) + i % 8 - 4 for i in range(240)]
    print(exponent([t * 1000 / 1024 for t in ticks]))
    print(exponent([560 - i * .4 + 8 * sin(i * .83) + 3 * sin(i * .19) for i in range(251)]))
