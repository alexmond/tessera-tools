package org.alexmond.tesseratools.geometry;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.apache.commons.geometry.euclidean.threed.RegionBSPTree3D;

/**
 * Shell topology. A solid shell must be closed. A composite surface may have a boundary.
 * An outer shell needs a positive volume. An inner shell needs a negative volume: its
 * normals point into the cavity.
 */
final class Shells {

	private Shells() {
	}

	/**
	 * True when the shell is one manifold piece, and closed when {@code closed} is
	 * required. {@code selfIntersection} also runs the costly 306 test.
	 */
	static boolean check(Face[] faces, double[][] xyz, double eps, boolean closed, int shellIndex,
			List<GeometryIssue> issues, String objectId, String where, boolean selfIntersection) {
		if (closed && faces.length < 4) {
			issues.add(GeometryIssue.of(GeometryCode.TOO_FEW_POLYGONS, objectId, where + " has fewer than 4 polygons"));
		}
		Edges edges = edges(faces);
		boolean badVertex = vertexBad(edges.links, closed);
		if (edges.nonManifold > 0 || badVertex) {
			issues.add(GeometryIssue.of(GeometryCode.NON_MANIFOLD, objectId, where + " is not a 2-manifold"));
		}
		if (closed && edges.open > 0) {
			issues.add(GeometryIssue.of(GeometryCode.SHELL_NOT_CLOSED, objectId,
					where + " has " + edges.open + " open edges"));
		}
		if (edges.flipped > 0) {
			issues.add(GeometryIssue.of(GeometryCode.POLYGON_WRONG_ORIENTATION, objectId,
					where + " has a face wound the wrong way"));
		}
		int parts = components(faces.length, edges.facesOnEdge);
		if (faces.length > 0 && parts != 1) {
			issues.add(GeometryIssue.of(GeometryCode.MULTIPLE_COMPONENTS, objectId,
					where + " has " + parts + " separate pieces"));
		}
		boolean manifold = edges.nonManifold == 0 && !badVertex && edges.flipped == 0 && parts == 1
				&& (!closed || (edges.open == 0 && faces.length >= 4));
		if (manifold) {
			measure(faces, xyz, eps, closed, shellIndex, issues, objectId, where, selfIntersection);
		}
		return manifold;
	}

	static void relate(List<Face[]> shells, boolean[] manifold, double[][] xyz, double eps, List<GeometryIssue> issues,
			String objectId) {
		duplicates(shells, issues, objectId);
		if (shells.size() < 2 || !manifold[0]) {
			return;
		}
		int[][] outer = Triangles.triangulate(shells.get(0), xyz, eps);
		if (outer == null) {
			return;
		}
		for (int i = 1; i < shells.size(); i++) {
			if (manifold[i]) {
				oneInner(outer, shells.get(i), xyz, eps, issues, objectId, i);
			}
		}
	}

	static void duplicateSolids(List<List<Face[]>> solids, List<GeometryIssue> issues, String objectId) {
		List<String> seen = new ArrayList<>();
		for (List<Face[]> solid : solids) {
			String signature = signature(solid);
			if (seen.contains(signature)) {
				issues.add(GeometryIssue.of(GeometryCode.DUPLICATED_SOLIDS, objectId, "two solids are the same"));
				return;
			}
			seen.add(signature);
		}
	}

	private static void measure(Face[] faces, double[][] xyz, double eps, boolean closed, int shellIndex,
			List<GeometryIssue> issues, String objectId, String where, boolean selfIntersection) {
		if (closed) {
			double volume = Math3.volume(faces, xyz);
			boolean outer = shellIndex == 0;
			if ((outer && volume <= eps) || (!outer && volume >= -eps)) {
				issues.add(GeometryIssue.of(GeometryCode.WRONG_ORIENTATION_SHELL, objectId,
						where + " points the wrong way"));
			}
		}
		if (!selfIntersection) {
			return;
		}
		int[][] tris = Triangles.triangulate(faces, xyz, eps);
		if (tris != null && Triangles.anyProperIntersection(tris, xyz, eps)) {
			issues.add(GeometryIssue.of(GeometryCode.SHELL_SELF_INTERSECTION, objectId, where + " intersects itself"));
		}
	}

	private static void oneInner(int[][] outer, Face[] inner, double[][] xyz, double eps, List<GeometryIssue> issues,
			String objectId, int index) {
		int[][] tris = Triangles.triangulate(inner, xyz, eps);
		if (tris != null && Triangles.shellsIntersect(outer, tris, xyz, eps)) {
			issues.add(GeometryIssue.of(GeometryCode.INTERSECTION_SHELLS, objectId,
					"inner shell " + index + " meets the outer shell"));
			return;
		}
		WhereCount count = countVertices(inner, outer, xyz, eps);
		if (count.boundary > 0 || (count.inside > 0 && count.outside > 0)) {
			issues.add(GeometryIssue.of(GeometryCode.INTERSECTION_SHELLS, objectId,
					"inner shell " + index + " meets the outer shell"));
		}
		else if (count.outside > 0 && count.inside == 0 && count.unknown == 0) {
			issues.add(GeometryIssue.of(GeometryCode.INNER_SHELL_OUTSIDE, objectId,
					"inner shell " + index + " is outside the outer shell"));
		}
	}

	private static WhereCount countVertices(Face[] inner, int[][] outer, double[][] xyz, double eps) {
		WhereCount count = new WhereCount();
		Set<Integer> indexes = vertices(inner);
		RegionBSPTree3D tree = Volumes.tree(outer, xyz, eps);
		if (tree == null) {
			count.unknown = indexes.size();
			return count;
		}
		for (int index : indexes) {
			switch (Volumes.locate(tree, xyz[index], outer, xyz, eps)) {
				case INSIDE -> count.inside++;
				case OUTSIDE -> count.outside++;
				case BOUNDARY -> count.boundary++;
				case UNKNOWN -> count.unknown++;
			}
		}
		return count;
	}

	private static void duplicates(List<Face[]> shells, List<GeometryIssue> issues, String objectId) {
		List<String> seen = new ArrayList<>();
		for (Face[] shell : shells) {
			String signature = signature(Collections.singletonList(shell));
			if (seen.contains(signature)) {
				issues.add(GeometryIssue.of(GeometryCode.DUPLICATED_SHELLS, objectId, "two shells are the same"));
				return;
			}
			seen.add(signature);
		}
	}

	private static String signature(List<Face[]> shells) {
		List<String> keys = new ArrayList<>();
		for (Face[] shell : shells) {
			for (Face face : shell) {
				keys.add(faceKey(face));
			}
		}
		Collections.sort(keys);
		return String.join("|", keys);
	}

	private static String faceKey(Face face) {
		StringBuilder text = new StringBuilder();
		for (int[] ring : face.rings()) {
			text.append(cycle(ring)).append(';');
		}
		return text.toString();
	}

	private static String cycle(int[] ring) {
		if (ring.length == 0) {
			return "";
		}
		int start = 0;
		for (int i = 1; i < ring.length; i++) {
			if (ring[i] < ring[start]) {
				start = i;
			}
		}
		String forward = walk(ring, start, 1);
		String backward = walk(ring, start, -1);
		return (forward.compareTo(backward) <= 0) ? forward : backward;
	}

	private static String walk(int[] ring, int start, int dir) {
		StringBuilder text = new StringBuilder();
		for (int i = 0; i < ring.length; i++) {
			text.append(ring[Math.floorMod(start + dir * i, ring.length)]).append(',');
		}
		return text.toString();
	}

	private static Edges edges(Face[] faces) {
		Edges edges = new Edges();
		for (int f = 0; f < faces.length; f++) {
			for (int[] ring : faces[f].rings()) {
				for (int i = 0; i < ring.length; i++) {
					int a = ring[i];
					int b = ring[(i + 1) % ring.length];
					if (a == b) {
						continue;
					}
					long key = key(a, b);
					int[] count = edges.counts.computeIfAbsent(key, (ignored) -> new int[2]);
					count[(a < b) ? 0 : 1]++;
					edges.facesOnEdge.computeIfAbsent(key, (ignored) -> new ArrayList<>()).add(f);
					int prev = ring[Math.floorMod(i - 1, ring.length)];
					if (prev != b) {
						edges.links.computeIfAbsent(a, (ignored) -> new ArrayList<>()).add(new int[] { prev, b });
					}
				}
			}
		}
		for (int[] count : edges.counts.values()) {
			int total = count[0] + count[1];
			if (total > 2) {
				edges.nonManifold++;
			}
			else if (total == 2 && (count[0] == 0 || count[1] == 0)) {
				edges.flipped++;
			}
			else if (total == 1) {
				edges.open++;
			}
		}
		return edges;
	}

	private static boolean vertexBad(Map<Integer, List<int[]>> links, boolean closed) {
		for (List<int[]> link : links.values()) {
			if (linkBad(link, closed)) {
				return true;
			}
		}
		return false;
	}

	private static boolean linkBad(List<int[]> link, boolean closed) {
		if (link.isEmpty()) {
			return closed;
		}
		Map<Integer, Integer> degree = new HashMap<>();
		for (int[] edge : link) {
			degree.merge(edge[0], 1, Integer::sum);
			degree.merge(edge[1], 1, Integer::sum);
		}
		int endpoints = 0;
		for (int n : degree.values()) {
			if (n > 2) {
				return true;
			}
			if (n == 1) {
				endpoints++;
			}
		}
		if (components(link) != 1) {
			return true;
		}
		// A path (two ends) is the boundary of an open shell. Open edges are reported
		// separately.
		return endpoints != 0 && endpoints != 2;
	}

	private static int components(List<int[]> link) {
		Map<Integer, Integer> parent = new HashMap<>();
		for (int[] edge : link) {
			parent.putIfAbsent(edge[0], edge[0]);
			parent.putIfAbsent(edge[1], edge[1]);
			parent.put(find(parent, edge[0]), find(parent, edge[1]));
		}
		Set<Integer> roots = new HashSet<>();
		for (int node : parent.keySet()) {
			roots.add(find(parent, node));
		}
		return roots.size();
	}

	private static int components(int faceCount, Map<Long, List<Integer>> facesOnEdge) {
		int[] parent = new int[faceCount];
		for (int i = 0; i < faceCount; i++) {
			parent[i] = i;
		}
		for (List<Integer> ids : facesOnEdge.values()) {
			for (int i = 1; i < ids.size(); i++) {
				parent[find(parent, ids.get(0))] = find(parent, ids.get(i));
			}
		}
		Set<Integer> roots = new HashSet<>();
		for (int i = 0; i < faceCount; i++) {
			roots.add(find(parent, i));
		}
		return roots.size();
	}

	private static int find(int[] parent, int node) {
		int root = node;
		while (parent[root] != root) {
			root = parent[root];
		}
		return root;
	}

	private static int find(Map<Integer, Integer> parent, int node) {
		int root = node;
		while (parent.get(root) != root) {
			root = parent.get(root);
		}
		return root;
	}

	private static long key(int a, int b) {
		int lo = Math.min(a, b);
		int hi = Math.max(a, b);
		return ((long) lo << 32) | (hi & 0xffffffffL);
	}

	private static Set<Integer> vertices(Face[] faces) {
		Set<Integer> indexes = new HashSet<>();
		for (Face face : faces) {
			for (int[] ring : face.rings()) {
				for (int index : ring) {
					indexes.add(index);
				}
			}
		}
		return indexes;
	}

	private static final class Edges {

		private final Map<Long, int[]> counts = new HashMap<>();

		private final Map<Long, List<Integer>> facesOnEdge = new HashMap<>();

		private final Map<Integer, List<int[]>> links = new HashMap<>();

		private int open;

		private int flipped;

		private int nonManifold;

	}

	private static final class WhereCount {

		private int inside;

		private int outside;

		private int boundary;

		private int unknown;

	}

}
