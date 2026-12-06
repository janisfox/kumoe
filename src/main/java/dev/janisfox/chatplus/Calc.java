package dev.janisfox.chatplus;

import java.util.Locale;

/**
 * Tiny expression calculator for {@code /kumoe calc}: {@code + - * / ^}, parentheses, and SkyBlock suffixes
 * {@code k m b t} (thousand .. trillion) and {@code stack(s)} (x64), e.g. {@code 2.5m * 3 + 4 stacks}.
 */
final class Calc {
	private final String s;
	private int pos;

	private Calc(String s) {
		this.s = s.toLowerCase(Locale.ROOT).replace(",", "");
	}

	static double eval(String expression) {
		Calc c = new Calc(expression);
		double v = c.expr();
		c.skip();
		if (c.pos < c.s.length()) throw new IllegalArgumentException("Unexpected '" + c.s.charAt(c.pos) + "' at " + (c.pos + 1));
		if (Double.isNaN(v) || Double.isInfinite(v)) throw new IllegalArgumentException("Not a finite number");
		return v;
	}

	private void skip() {
		while (pos < s.length() && s.charAt(pos) == ' ') pos++;
	}

	private boolean eat(char c) {
		skip();
		if (pos < s.length() && s.charAt(pos) == c) {
			pos++;
			return true;
		}
		return false;
	}

	private double expr() {
		double v = term();
		while (true) {
			if (eat('+')) v += term();
			else if (eat('-')) v -= term();
			else return v;
		}
	}

	private double term() {
		double v = power();
		while (true) {
			if (eat('*') || eat('x')) v *= power();
			else if (eat('/')) v /= power();
			else return v;
		}
	}

	private double power() {
		double base = unary();
		if (eat('^')) return Math.pow(base, power());
		return base;
	}

	private double unary() {
		if (eat('-')) return -unary();
		if (eat('+')) return unary();
		return suffixed(primary());
	}

	private double primary() {
		if (eat('(')) {
			double v = expr();
			if (!eat(')')) throw new IllegalArgumentException("Missing )");
			return v;
		}
		skip();
		int start = pos;
		while (pos < s.length() && (Character.isDigit(s.charAt(pos)) || s.charAt(pos) == '.')) pos++;
		if (start == pos) throw new IllegalArgumentException(pos < s.length() ? "Unexpected '" + s.charAt(pos) + "'" : "Expression ends too early");
		try {
			return Double.parseDouble(s.substring(start, pos));
		} catch (NumberFormatException e) {
			throw new IllegalArgumentException("Bad number '" + s.substring(start, pos) + "'");
		}
	}

	private double suffixed(double v) {
		while (true) {
			skip();
			if (pos >= s.length()) return v;
			char c = s.charAt(pos);
			if (c == 'k') v *= 1e3;
			else if (c == 'm') v *= 1e6;
			else if (c == 'b') v *= 1e9;
			else if (c == 't') v *= 1e12;
			else if (s.startsWith("stacks", pos)) {
				v *= 64;
				pos += 5;
			} else if (s.startsWith("stack", pos)) {
				v *= 64;
				pos += 4;
			} else return v;
			pos++;
		}
	}
}
