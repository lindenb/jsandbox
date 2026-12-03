package sandbox.jena;

import java.util.HashSet;
import java.util.Objects;
import java.util.Set;
import java.util.Spliterator;
import java.util.Spliterators;
import java.util.stream.Stream;
import java.util.stream.StreamSupport;

import org.apache.jena.rdf.model.Model;
import org.apache.jena.rdf.model.Property;
import org.apache.jena.rdf.model.Resource;
import org.apache.jena.util.iterator.ExtendedIterator;
import org.apache.jena.vocabulary.RDFS;

/** utilities for JENA */
public class JenaUtils {

/** convert jena ExtendedIterator to Stream */
public static <T> Stream<T> stream(final ExtendedIterator<T> iter) {
	final Spliterator<T> stmt =  Spliterators.spliteratorUnknownSize(
			iter,  Spliterator.ORDERED);
	return StreamSupport.stream(stmt,false).onClose(()->{iter.close();});
	}
/** find all descendants of resource 'subject' in model using subClassOf */
public static Set<Resource> findAllSubClassesOf(final Model model,final Resource root,final Property subClassOf) {
	final Set<Resource> set = new HashSet<>();
	final Set<Resource> remains = new HashSet<>();
	remains.add(Objects.requireNonNull(root));
	while(!remains.isEmpty()) {
		final Resource r = remains.iterator().next();
		remains.remove(r);
		set.add(r);
		
		JenaUtils .stream(model.listResourcesWithProperty(subClassOf, r))
			.filter(R->!set.contains(R))
			.filter(R->!remains.contains(R))
			.forEach(R->remains.add(r));
		}
	return set;
	}
/** find all descendants of resource 'subject' in model using rdfs:subClassOf */
public static Set<Resource> findAllSubClassesOf(final Model model,final Resource root) {
	return findAllSubClassesOf(model,root,RDFS.subClassOf);
	}
}
