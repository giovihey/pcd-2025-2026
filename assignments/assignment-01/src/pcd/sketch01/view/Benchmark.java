package pcd.sketch01.view;

import pcd.sketch01.controller.MassiveBoardConf;
import pcd.sketch01.model.*;
import pcd.sketch01.solver.*;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;
import java.util.function.Supplier;

/**
 * Headless performance test (no view, fixed time step).
 * Usage: Benchmark [resting|huge]
 * - resting: the massive board (4500 small balls, mostly at rest)
 * - huge   : 20000 small balls, mostly at rest: more work per frame
 * 
 * It prints:
 * - how the time of a frame is split among the phases (to discuss Amdahl's law)
 * - the time of the initial sequential version
 * - for 1, 2, 4, ... threads, the time of the multi-threaded and of the executor version,
 *   with the speedup S = T(1 thread) / T(N threads), the efficiency E = S / N,
 *   and the speedup w.r.t. the initial sequential version.
 */
public class Benchmark {

	private static final int WARMUP_FRAMES = 200;
	private static final int FRAMES = 1000;
	private static final long DT = 16;

	/** 200 x 100 small balls. */
	static class HugeConf extends MassiveBoardConf {
		@Override
		public List<Ball> getSmallBalls() {
			List<Ball> res = new ArrayList<>();
			for (int row = 0; row < 100; row++) {
				for (int col = 0; col < 200; col++) {
					res.add(new Ball(new P2d(-1.49 + col * 0.015, -0.6 + row * 0.015), 0.01, 0.25, new V2d(0, 0)));
				}
			}
			return res;
		}
	}

	public static void main(String[] args) {
		String scenario = args.length > 0 ? args[0] : "resting";
		boolean huge = scenario.equals("huge");
		Supplier<BoardConf> conf = huge ? HugeConf::new : MassiveBoardConf::new;
		int cores = Runtime.getRuntime().availableProcessors();

		System.out.println("scenario: " + scenario + ", cores: " + cores + ", frames: " + FRAMES);
		System.out.println();
		profile(conf, cores);

		double tSeq = measure(conf, b -> new SequentialSolver(b), huge ? 1 : 3, huge ? 3 : 20);
		System.out.printf("%nsequential (initial solution, O(n^2)): %.3f ms/frame%n%n", tSeq);

		List<Integer> counts = threadCounts(cores);
		double[] thr = new double[counts.size()];
		double[] exe = new double[counts.size()];
		for (int i = 0; i < counts.size(); i++) {
			int n = counts.get(i);
			thr[i] = measure(conf, b -> new ThreadSolver(b, n), WARMUP_FRAMES, FRAMES);
			exe[i] = measure(conf, b -> new ExecutorSolver(b, n, 4 * n), WARMUP_FRAMES, FRAMES);
		}

		System.out.println("          |            multi-threaded            |               executor");
		System.out.println("  threads |  ms/frame     S     E   vs sequential |  ms/frame     S     E   vs sequential");
		for (int i = 0; i < counts.size(); i++) {
			int n = counts.get(i);
			System.out.printf("  %7d |  %8.3f %5.2f %4.0f%%  %10.1fx    |  %8.3f %5.2f %4.0f%%  %10.1fx%n", n,
					thr[i], thr[0] / thr[i], 100 * thr[0] / thr[i] / n, tSeq / thr[i],
					exe[i], exe[0] / exe[i], 100 * exe[0] / exe[i] / n, tSeq / exe[i]);
		}
	}

	/** 1, 2, 4, 8, ... up to the number of cores (included). */
	private static List<Integer> threadCounts(int cores) {
		List<Integer> res = new ArrayList<>();
		for (int n = 1; n < cores; n *= 2) {
			res.add(n);
		}
		res.add(cores);
		return res;
	}

	private static Board newBoard(Supplier<BoardConf> conf) {
		Board board = new Board();
		board.init(conf.get());
		board.getKickQueue().post(board.getPlayerBall(), new V2d(1, 1));
		return board;
	}

	/** Average time of a frame, in ms. */
	private static double measure(Supplier<BoardConf> conf, Function<Board, CollisionSolver> factory, int warmup, int frames) {
		Board board = newBoard(conf);
		CollisionSolver solver = factory.apply(board);
		for (int i = 0; i < warmup; i++) {
			board.updateState(DT, solver);
		}
		long t0 = System.nanoTime();
		for (int i = 0; i < frames; i++) {
			board.updateState(DT, solver);
		}
		double ms = (System.nanoTime() - t0) / 1e6 / frames;
		solver.shutdown();
		return ms;
	}

	/** Time spent in each phase of a frame (grid based, single thread): shows what can be parallelised. */
	private static void profile(Supplier<BoardConf> conf, int n) {
		Board board = newBoard(conf);
		Grid grid = new Grid(board);
		long[] t = new long[5];
		String[] names = { "positions (serial, parallelisable)", "grid build (serial)",
				"collisions small balls (parallel)", "player/bot balls (serial)", "holes (serial)" };

		for (int i = 0; i < WARMUP_FRAMES + FRAMES; i++) {
			long a = System.nanoTime();
			board.applyKicks();
			board.updatePositions(DT);
			long b = System.nanoTime();
			grid.build();
			long c = System.nanoTime();
			grid.resolveRows(0, grid.getRows());
			long d = System.nanoTime();
			board.resolveMainBalls();
			long e = System.nanoTime();
			board.handleHoles();
			long f = System.nanoTime();
			if (i >= WARMUP_FRAMES) {
				t[0] += b - a; t[1] += c - b; t[2] += d - c; t[3] += e - d; t[4] += f - e;
			}
		}
		long total = 0;
		for (long x : t) total += x;
		System.out.printf("phases of a frame, 1 thread (%.3f ms/frame):%n", total / 1e6 / FRAMES);
		for (int i = 0; i < t.length; i++) {
			System.out.printf("  %-40s %.3f ms  %4.1f%%%n", names[i], t[i] / 1e6 / FRAMES, 100.0 * t[i] / total);
		}
		double p = (double) t[2] / total;
		System.out.printf("Amdahl upper bound with %d threads (only collisions in parallel): %.2fx%n", n, 1 / ((1 - p) + p / n));
	}
}
